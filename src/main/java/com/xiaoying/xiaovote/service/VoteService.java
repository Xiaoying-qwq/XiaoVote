package com.xiaoying.xiaovote.service;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.db.BallotRepository;
import com.xiaoying.xiaovote.db.Database;
import com.xiaoying.xiaovote.db.OptOutRepository;
import com.xiaoying.xiaovote.db.PlayerRepository;
import com.xiaoying.xiaovote.db.VoteRepository;
import com.xiaoying.xiaovote.db.model.Ballot;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteCenterEntry;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.db.model.VoteType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

public final class VoteService {

    private final XiaoVotePlugin plugin;
    private final Database database;
    private final VoteRepository voteRepository;
    private final BallotRepository ballotRepository;
    private final OptOutRepository optOutRepository;
    private final PlayerRepository playerRepository;

    public VoteService(XiaoVotePlugin plugin, Database database, VoteRepository voteRepository,
                       BallotRepository ballotRepository, OptOutRepository optOutRepository,
                       PlayerRepository playerRepository) {
        this.plugin = plugin;
        this.database = database;
        this.voteRepository = voteRepository;
        this.ballotRepository = ballotRepository;
        this.optOutRepository = optOutRepository;
        this.playerRepository = playerRepository;
    }

    public List<Vote> list(VoteStatus status) {
        return database.call(connection -> voteRepository.findAll(connection, status));
    }

    public Vote find(long id) {
        return database.call(connection -> voteRepository.findById(connection, id));
    }

    public Vote get(long id) {
        Vote vote = find(id);
        if (vote == null) {
            throw new VoteException("投票不存在或已被删除");
        }
        return vote;
    }

    public Vote create(VoteDraft draft) {
        VoteDraft normalized = normalizeAndValidate(draft);
        long now = System.currentTimeMillis();
        return database.transaction(connection -> {
            long id = voteRepository.insert(connection, normalized, now);
            voteRepository.insertOptions(connection, id, optionsFor(normalized));
            return voteRepository.findById(connection, id);
        });
    }

    public Vote updateDraft(long id, VoteDraft draft) {
        VoteDraft normalized = normalizeAndValidate(draft);
        return database.transaction(connection -> {
            Vote existing = voteRepository.findById(connection, id);
            if (existing == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (existing.status() != VoteStatus.DRAFT) {
                throw new VoteException("只有草稿状态的投票可以编辑");
            }
            voteRepository.updateDraft(connection, id, normalized);
            voteRepository.insertOptions(connection, id, optionsFor(normalized));
            return voteRepository.findById(connection, id);
        });
    }

    public Vote publish(long id) {
        long now = System.currentTimeMillis();
        return database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, id);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (vote.status() != VoteStatus.DRAFT) {
                throw new VoteException("只有草稿状态的投票可以发布");
            }
            if (vote.endAt() != null && vote.endAt() <= now) {
                throw new VoteException("截止时间已过，请先修改截止时间");
            }
            if (voteRepository.publish(connection, id, now) == 0) {
                throw new VoteException("发布失败，请刷新后重试");
            }
            return voteRepository.findById(connection, id);
        });
    }

    public Vote close(long id) {
        long now = System.currentTimeMillis();
        return database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, id);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (vote.status() != VoteStatus.ACTIVE) {
                throw new VoteException("只有进行中的投票可以结束");
            }
            if (voteRepository.close(connection, id, now) == 0) {
                throw new VoteException("结束失败，请刷新后重试");
            }
            return voteRepository.findById(connection, id);
        });
    }

    public Vote updateDeadline(long id, Long endAt) {
        long now = System.currentTimeMillis();
        return database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, id);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (vote.status() == VoteStatus.CLOSED) {
                throw new VoteException("已结束的投票不能修改截止时间");
            }
            if (endAt != null && endAt <= now) {
                throw new VoteException("截止时间必须晚于当前时间，提前结束请使用结束投票");
            }
            if (voteRepository.updateDeadline(connection, id, endAt) == 0) {
                throw new VoteException("修改截止时间失败，请刷新后重试");
            }
            return voteRepository.findById(connection, id);
        });
    }

    public void delete(long id) {
        database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, id);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            voteRepository.delete(connection, id);
            return null;
        });
    }

    public VoteStats stats(long id) {
        return database.call(connection -> {
            Vote vote = voteRepository.findById(connection, id);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            List<Ballot> ballots = ballotRepository.findByVote(connection, id);
            return VoteStats.of(vote, ballots);
        });
    }

    public List<VoteCenterEntry> centerEntries(UUID playerUuid) {
        return database.call(connection -> {
            boolean optedOut = optOutRepository.exists(connection, playerUuid);
            List<VoteCenterEntry> entries = new ArrayList<>();

            for (Vote vote : voteRepository.findAll(connection, VoteStatus.ACTIVE)) {
                Ballot ballot = ballotRepository.find(connection, vote.id(), playerUuid);
                boolean canVote = ballot == null
                        || ballot.abstained()
                        || (vote.allowRevote() && !ballot.abstained());
                entries.add(new VoteCenterEntry(vote, ballot, optedOut, canVote));
            }
            for (Vote vote : voteRepository.findAll(connection, VoteStatus.CLOSED)) {
                Ballot ballot = ballotRepository.find(connection, vote.id(), playerUuid);
                entries.add(new VoteCenterEntry(vote, ballot, optedOut, false));
            }

            entries.sort((left, right) -> {
                boolean leftActive = left.vote().isActive();
                boolean rightActive = right.vote().isActive();
                if (leftActive != rightActive) {
                    return leftActive ? -1 : 1;
                }
                long leftTime = leftActive
                        ? firstNonNull(left.vote().publishedAt(), left.vote().createdAt())
                        : firstNonNull(left.vote().closedAt(), left.vote().createdAt());
                long rightTime = rightActive
                        ? firstNonNull(right.vote().publishedAt(), right.vote().createdAt())
                        : firstNonNull(right.vote().closedAt(), right.vote().createdAt());
                return Long.compare(rightTime, leftTime);
            });
            return entries;
        });
    }

    public List<Vote> pendingActive(UUID playerUuid) {
        return database.call(connection -> {
            if (optOutRepository.exists(connection, playerUuid)) {
                return List.of();
            }
            return voteRepository.findActiveWithoutBallot(connection, playerUuid);
        });
    }

    public int closeExpired() {
        long now = System.currentTimeMillis();
        return database.call(connection -> voteRepository.closeExpired(connection, now));
    }

    public void touchPlayer(UUID playerUuid, String playerName) {
        long now = System.currentTimeMillis();
        database.call(connection -> {
            playerRepository.upsert(connection, playerUuid, playerName, now);
            return null;
        });
    }

    public int count(VoteStatus status) {
        return database.call(connection -> voteRepository.count(connection, status));
    }

    public int countAll() {
        return database.call(connection -> voteRepository.countAll(connection));
    }

    public int countTotalBallots() {
        return database.call(connection -> ballotRepository.countAll(connection));
    }

    public int countKnownPlayers() {
        return database.call(connection -> playerRepository.count(connection));
    }

    private VoteDraft normalizeAndValidate(VoteDraft draft) {
        if (draft == null) {
            throw new VoteException("投票内容不能为空");
        }
        int maxTitle = plugin.getSettings().maxTitleLength;
        int maxBody = plugin.getSettings().maxBodyLength;
        int maxOption = plugin.getSettings().maxOptionLength;
        int maxOptions = plugin.getSettings().maxOptions;

        String title = trim(draft.title());
        String body = trim(draft.body());
        if (title.isEmpty()) {
            throw new VoteException("投票标题不能为空");
        }
        if (title.length() > maxTitle) {
            throw new VoteException("投票标题不能超过 " + maxTitle + " 个字符");
        }
        if (body.isEmpty()) {
            throw new VoteException("投票正文不能为空");
        }
        if (body.length() > maxBody) {
            throw new VoteException("投票正文不能超过 " + maxBody + " 个字符");
        }
        if (draft.type() == null) {
            throw new VoteException("投票类型无效");
        }
        if (draft.endAt() != null && draft.endAt() <= System.currentTimeMillis()) {
            throw new VoteException("截止时间必须晚于当前时间");
        }

        String redText = null;
        String blueText = null;
        List<String> options;

        if (draft.type() == VoteType.RED_BLUE) {
            redText = trim(draft.redText());
            blueText = trim(draft.blueText());
            if (redText.isEmpty() || blueText.isEmpty()) {
                throw new VoteException("红方和蓝方观点都不能为空");
            }
            if (redText.length() > maxBody || blueText.length() > maxBody) {
                throw new VoteException("红蓝方观点不能超过 " + maxBody + " 个字符");
            }
            options = List.of();
        } else {
            options = new ArrayList<>();
            for (String raw : draft.options()) {
                String option = trim(raw);
                if (option.isEmpty()) {
                    throw new VoteException("投票选项不能为空");
                }
                if (option.length() > maxOption) {
                    throw new VoteException("投票选项不能超过 " + maxOption + " 个字符");
                }
                options.add(option);
            }
            if (options.size() < 2) {
                throw new VoteException("至少需要两个投票选项");
            }
            if (options.size() > maxOptions) {
                throw new VoteException("投票选项不能超过 " + maxOptions + " 个");
            }
            if (new LinkedHashSet<>(options).size() != options.size()) {
                throw new VoteException("投票选项不能重复");
            }
        }

        return new VoteDraft(title, body, draft.type(), draft.allowAnonymous(), draft.allowRevote(),
                draft.colorCodes(), redText, blueText, draft.endAt(), options, draft.createdBy());
    }

    private List<String> optionsFor(VoteDraft draft) {
        if (draft.type() == VoteType.RED_BLUE) {
            return List.of("红方", "蓝方");
        }
        return draft.options();
    }

    private static long firstNonNull(Long value, long fallback) {
        return value == null ? fallback : value;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
