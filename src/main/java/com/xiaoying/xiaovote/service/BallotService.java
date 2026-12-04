package com.xiaoying.xiaovote.service;

import com.xiaoying.xiaovote.db.BallotRepository;
import com.xiaoying.xiaovote.db.Database;
import com.xiaoying.xiaovote.db.VoteRepository;
import com.xiaoying.xiaovote.db.model.Ballot;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.db.model.VoteStatus;
import com.xiaoying.xiaovote.db.model.VoteOption;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class BallotService {

    private final Database database;
    private final VoteRepository voteRepository;
    private final BallotRepository ballotRepository;

    public BallotService(Database database, VoteRepository voteRepository, BallotRepository ballotRepository) {
        this.database = database;
        this.voteRepository = voteRepository;
        this.ballotRepository = ballotRepository;
    }

    public VoteStats submitVote(long voteId, UUID playerUuid, String playerName,
                                List<Long> optionIds, boolean anonymous) {
        long now = System.currentTimeMillis();
        database.call(connection -> voteRepository.closeExpired(connection, now));

        return database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, voteId);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (vote.status() != VoteStatus.ACTIVE) {
                throw new VoteException("投票已结束", true);
            }
            if (vote.endAt() != null && vote.endAt() <= System.currentTimeMillis()) {
                throw new VoteException("投票已结束", true);
            }

            Ballot existing = ballotRepository.find(connection, voteId, playerUuid);
            if (existing != null && !existing.abstained() && !vote.allowRevote()) {
                throw new VoteException("本投票不允许改票");
            }
            if (anonymous && !vote.allowAnonymous()) {
                throw new VoteException("本投票不允许匿名投票");
            }

            List<Long> selected = normalizeSelection(optionIds);
            validateSelection(vote, selected);
            ballotRepository.upsert(connection, voteId, playerUuid, safeName(playerName),
                    anonymous, false, selected, System.currentTimeMillis());

            List<Ballot> ballots = ballotRepository.findByVote(connection, voteId);
            return VoteStats.of(vote, ballots);
        });
    }

    public void abstain(long voteId, UUID playerUuid, String playerName) {
        long now = System.currentTimeMillis();
        database.call(connection -> voteRepository.closeExpired(connection, now));

        database.transaction(connection -> {
            Vote vote = voteRepository.findById(connection, voteId);
            if (vote == null) {
                throw new VoteException("投票不存在或已被删除");
            }
            if (vote.status() != VoteStatus.ACTIVE) {
                throw new VoteException("投票已结束", true);
            }
            if (vote.endAt() != null && vote.endAt() <= System.currentTimeMillis()) {
                throw new VoteException("投票已结束", true);
            }
            Ballot existing = ballotRepository.find(connection, voteId, playerUuid);
            if (existing != null && !existing.abstained() && !vote.allowRevote()) {
                throw new VoteException("本投票不允许改票");
            }
            ballotRepository.upsert(connection, voteId, playerUuid, safeName(playerName),
                    false, true, List.of(), System.currentTimeMillis());
            return null;
        });
    }

    public Ballot getBallot(long voteId, UUID playerUuid) {
        return database.call(connection -> ballotRepository.find(connection, voteId, playerUuid));
    }

    private List<Long> normalizeSelection(List<Long> optionIds) {
        if (optionIds == null) {
            return List.of();
        }
        List<Long> nonNull = new ArrayList<>();
        for (Long optionId : optionIds) {
            if (optionId != null) {
                nonNull.add(optionId);
            }
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>(nonNull);
        if (unique.size() != nonNull.size()) {
            throw new VoteException("投票选项不能重复");
        }
        return new ArrayList<>(unique);
    }

    private void validateSelection(Vote vote, List<Long> selected) {
        if (selected.isEmpty()) {
            throw new VoteException("请至少选择一个选项");
        }
        Set<Long> allowed = new HashSet<>(vote.optionIds());
        for (Long optionId : selected) {
            if (!allowed.contains(optionId)) {
                throw new VoteException("包含无效的投票选项");
            }
        }
        switch (vote.type()) {
            case SINGLE -> {
                if (selected.size() != 1) {
                    throw new VoteException("单选投票只能选择一个选项");
                }
            }
            case MULTI -> {
                if (selected.size() > vote.options().size()) {
                    throw new VoteException("多选数量超过选项总数");
                }
            }
            case RED_BLUE -> {
                if (selected.size() != 1) {
                    throw new VoteException("红蓝方投票只能选择一个阵营");
                }
                VoteOption option = vote.optionById(selected.getFirst());
                if (option == null || option.position() > 1) {
                    throw new VoteException("无效的红蓝方选项");
                }
            }
        }
    }

    private static String safeName(String playerName) {
        if (playerName == null || playerName.isBlank()) {
            return "未知";
        }
        return playerName.length() > 32 ? playerName.substring(0, 32) : playerName;
    }
}
