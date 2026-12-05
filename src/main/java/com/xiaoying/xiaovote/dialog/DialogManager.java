package com.xiaoying.xiaovote.dialog;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import com.xiaoying.xiaovote.db.model.Ballot;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteCenterEntry;
import com.xiaoying.xiaovote.db.model.VoteOption;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.db.model.VoteType;
import com.xiaoying.xiaovote.service.BallotService;
import com.xiaoying.xiaovote.service.OptOutService;
import com.xiaoying.xiaovote.service.VoteException;
import com.xiaoying.xiaovote.service.VoteService;
import com.xiaoying.xiaovote.util.FoliaScheduler;
import com.xiaoying.xiaovote.util.TextUtil;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.DialogRegistryEntry;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.Collectors;

public final class DialogManager {

    private final XiaoVotePlugin plugin;
    private final VoteService voteService;
    private final BallotService ballotService;
    private final OptOutService optOutService;
    private final ClickCallback.Options clickOptions;

    public DialogManager(XiaoVotePlugin plugin, VoteService voteService,
                         BallotService ballotService, OptOutService optOutService) {
        this.plugin = plugin;
        this.voteService = voteService;
        this.ballotService = ballotService;
        this.optOutService = optOutService;
        this.clickOptions = ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(30))
                .build();
    }

    public void showJoinVote(Player player, Vote vote) {
        showVoteDialog(player, vote, null, Set.of(), null, false);
    }

    public void sendChatReminder(Player player) {
        Component message = Component.text("你有未完成投票 ", NamedTextColor.YELLOW)
                .append(Component.text("[点击此处]", NamedTextColor.AQUA)
                        .decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand("/vote"))
                        .hoverEvent(HoverEvent.showText(Component.text("打开投票中心"))))
                .append(Component.text(" 完成投票", NamedTextColor.YELLOW));
        player.sendMessage(message);
    }

    public void openVoteCenter(Player player, int page) {
        UUID uuid = player.getUniqueId();
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                List<VoteCenterEntry> entries = voteService.centerEntries(uuid);
                boolean optedOut = optOutService.isOptedOut(uuid);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showCenter(player, entries, page, optedOut);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "加载投票中心失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "加载失败", "无法加载投票中心，请稍后再试。");
                    }
                });
            }
        });
    }

    public void openVote(Player player, long voteId) {
        UUID uuid = player.getUniqueId();
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                Vote vote = voteService.find(voteId);
                if (vote == null) {
                    FoliaScheduler.runEntity(plugin, player, () -> {
                        if (player.isOnline()) {
                            showErrorDialog(player, "无法打开投票", "投票不存在或已被删除。");
                        }
                    });
                    return;
                }
                Ballot ballot = ballotService.getBallot(voteId, uuid);
                if (!vote.isActive()) {
                    VoteStats stats = voteService.stats(voteId);
                    Set<Long> choice = choiceOf(ballot);
                    boolean anonymous = ballot != null && ballot.anonymous();
                    FoliaScheduler.runEntity(plugin, player, () -> {
                        if (player.isOnline()) {
                            showResultDialog(player, stats, choice, anonymous, null);
                        }
                    });
                    return;
                }
                if (ballot != null && !ballot.abstained() && !vote.allowRevote()) {
                    VoteStats stats = voteService.stats(voteId);
                    Set<Long> choice = choiceOf(ballot);
                    FoliaScheduler.runEntity(plugin, player, () -> {
                        if (player.isOnline()) {
                            showResultDialog(player, stats, choice, ballot.anonymous(),
                                    "你已投票，本投票不允许改票");
                        }
                    });
                    return;
                }
                boolean optedOut = optOutService.isOptedOut(uuid);
                Set<Long> preselected = ballot != null && !ballot.abstained()
                        ? new LinkedHashSet<>(ballot.optionIds())
                        : Set.of();
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showVoteDialog(player, vote, ballot, preselected, null, optedOut);
                    }
                });
            } catch (VoteException e) {
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "无法打开投票", e.getMessage());
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "打开投票失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "无法打开投票", "服务器处理失败，请稍后再试。");
                    }
                });
            }
        });
    }

    public void openResult(Player player, long voteId, String note) {
        UUID uuid = player.getUniqueId();
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                VoteStats stats = voteService.stats(voteId);
                Ballot ballot = ballotService.getBallot(voteId, uuid);
                Set<Long> choice = choiceOf(ballot);
                boolean anonymous = ballot != null && ballot.anonymous();
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showResultDialog(player, stats, choice, anonymous, note);
                    }
                });
            } catch (VoteException e) {
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "无法查看结果", e.getMessage());
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "加载投票结果失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "无法查看结果", "服务器处理失败，请稍后再试。");
                    }
                });
            }
        });
    }

    private void showVoteDialog(Player player, Vote vote, Ballot existing, Set<Long> preselected,
                                String error, boolean optedOut) {
        if (!player.isOnline()) {
            return;
        }
        if (vote.isRedBlue() && (vote.redOption() == null || vote.blueOption() == null)) {
            showErrorDialog(player, "投票数据异常", "红蓝方选项缺失，请联系管理员检查投票。");
            return;
        }
        if (!vote.isRedBlue() && vote.options().isEmpty()) {
            showErrorDialog(player, "投票数据异常", "投票选项缺失，请联系管理员检查投票。");
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        if (error != null && !error.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED), 250));
        }
        body.addAll(TextUtil.plainMessages(vote.body(), vote.colorCodes(), NamedTextColor.GRAY, 250));

        if (vote.isRedBlue()) {
            body.add(DialogBody.plainMessage(
                    Component.text("红方观点", NamedTextColor.RED).decorate(TextDecoration.BOLD), 250));
            body.addAll(TextUtil.plainMessages(vote.redText(), vote.colorCodes(), NamedTextColor.RED, 250));
            body.add(DialogBody.plainMessage(
                    Component.text("蓝方观点", NamedTextColor.BLUE).decorate(TextDecoration.BOLD), 250));
            body.addAll(TextUtil.plainMessages(vote.blueText(), vote.colorCodes(), NamedTextColor.BLUE, 250));
        }

        if (vote.endAt() != null) {
            body.add(DialogBody.plainMessage(
                    Component.text("截止时间：" + TextUtil.formatTime(vote.endAt()), NamedTextColor.YELLOW), 250));
        }
        if (existing != null) {
            if (existing.abstained()) {
                body.add(DialogBody.plainMessage(Component.text("你已弃权，可以重新投票。", NamedTextColor.YELLOW), 250));
            } else if (vote.allowRevote()) {
                body.add(DialogBody.plainMessage(Component.text("你已投票，可以重新选择并覆盖。", NamedTextColor.YELLOW), 250));
            } else {
                body.add(DialogBody.plainMessage(Component.text("你已投票，不能修改。", NamedTextColor.RED), 250));
            }
        }
        if (optedOut) {
            body.add(DialogBody.plainMessage(
                    Component.text("你已永久关闭自动弹窗，本次为手动投票。", NamedTextColor.GRAY), 250));
        }
        body.add(DialogBody.plainMessage(Component.text(vote.isRedBlue()
                ? "请选择你的立场。"
                : "勾选选项后点击确认提交。", NamedTextColor.GRAY), 250));

        Set<Long> selected = preselected == null ? Set.of() : preselected;
        List<DialogInput> inputs = new ArrayList<>();
        if (!vote.isRedBlue()) {
            for (VoteOption option : vote.options()) {
                inputs.add(DialogInput.bool(
                        "opt_" + option.id(),
                        Component.text(option.label()),
                        selected.contains(option.id()),
                        "✔",
                        ""
                ));
            }
        }

        List<ActionButton> actions = new ArrayList<>();
        if (existing != null && !existing.abstained() && !vote.allowRevote()) {
            actions.add(button(player, "barrier", "关闭", null, 120,
                    response -> FoliaScheduler.runEntity(plugin, player, player::closeDialog)));
        } else {
            if (vote.isRedBlue()) {
                VoteOption red = vote.redOption();
                VoteOption blue = vote.blueOption();
                actions.add(button(player, "red_dye", "选择红方", null, 120,
                        response -> submitSide(player, vote, red.id(), false)));
                actions.add(button(player, "blue_dye", "选择蓝方", null, 120,
                        response -> submitSide(player, vote, blue.id(), false)));
                if (vote.allowAnonymous()) {
                    actions.add(button(player, "name_tag", "匿名投票", "匿名提交，不显示你的 ID", 120,
                            response -> openAnonymousSide(player, vote, existing, optedOut)));
                }
            } else {
                actions.add(button(player, "lime_dye", "确认提交", null, 120,
                        response -> submit(player, vote, readSelected(vote, response), false)));
                if (vote.allowAnonymous()) {
                    actions.add(button(player, "name_tag", "匿名投票", "匿名提交，不显示你的 ID", 120,
                            response -> submit(player, vote, readSelected(vote, response), true)));
                }
            }
            actions.add(button(player, "white_dye", "弃权", "本次弃权，之后可在投票中心重新投票", 120,
                    response -> abstain(player, vote)));
            if (!optedOut) {
                actions.add(button(player, "barrier", "永久关闭", "以后不再自动弹出任何投票", 120,
                        response -> requestOptOut(player, vote, existing, readSelected(vote, response), false)));
            }
        }

        DialogBase base = base(TextUtil.text(vote.title(), vote.colorCodes(), NamedTextColor.GOLD), body, inputs);
        show(player, build(base, DialogType.multiAction(actions, null, 1)));
    }

    private void submit(Player player, Vote vote, Set<Long> selected, boolean anonymous) {
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        List<Long> optionIds = new ArrayList<>(selected);
        FoliaScheduler.runAsync(plugin, () -> {
            boolean optedOut;
            try {
                optedOut = optOutService.isOptedOut(uuid);
            } catch (Exception ignored) {
                optedOut = false;
            }
            try {
                VoteStats stats = ballotService.submitVote(vote.id(), uuid, playerName, optionIds, anonymous);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showResultDialog(player, stats, selected, anonymous, null);
                    }
                });
            } catch (VoteException e) {
                boolean currentOptedOut = optedOut;
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (e.isClosed()) {
                        openResult(player, vote.id(), e.getMessage());
                    } else if (e.getMessage().contains("不存在")) {
                        showErrorDialog(player, "无法投票", e.getMessage());
                    } else {
                        showVoteDialog(player, vote, null, selected, e.getMessage(), currentOptedOut);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "提交投票失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "投票失败", "服务器处理失败，请稍后再试。");
                    }
                });
            }
        });
    }

    private void submitSide(Player player, Vote vote, long optionId, boolean anonymous) {
        submit(player, vote, Set.of(optionId), anonymous);
    }

    private void abstain(Player player, Vote vote) {
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        FoliaScheduler.runAsync(plugin, () -> {
            boolean optedOut;
            try {
                optedOut = optOutService.isOptedOut(uuid);
            } catch (Exception ignored) {
                optedOut = false;
            }
            try {
                ballotService.abstain(vote.id(), uuid, playerName);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("已弃权，可在 /vote 中重新投票。", NamedTextColor.YELLOW));
                    }
                });
            } catch (VoteException e) {
                boolean currentOptedOut = optedOut;
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (e.isClosed()) {
                        openResult(player, vote.id(), e.getMessage());
                    } else if (e.getMessage().contains("不存在")) {
                        showErrorDialog(player, "无法弃权", e.getMessage());
                    } else {
                        showVoteDialog(player, vote, null, Set.of(), e.getMessage(), currentOptedOut);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "弃权失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "弃权失败", "服务器处理失败，请稍后再试。");
                    }
                });
            }
        });
    }

    private void requestOptOut(Player player, Vote vote, Ballot existing, Set<Long> preselected, boolean optedOut) {
        if (optedOut) {
            FoliaScheduler.runEntity(plugin, player, () -> {
                if (player.isOnline()) {
                    player.sendMessage(Component.text("你已经永久关闭了投票自动弹窗。", NamedTextColor.YELLOW));
                }
            });
            return;
        }
        FoliaScheduler.runEntityDelayed(plugin, player, () -> {
            if (player.isOnline()) {
                showOptOutConfirm(player, vote, existing, preselected);
            }
        }, 1);
    }

    private void showOptOutConfirm(Player player, Vote vote, Ballot existing, Set<Long> preselected) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("确定以后不再自动弹出任何投票吗？", NamedTextColor.WHITE), 250));
        body.add(DialogBody.plainMessage(Component.text("你仍然可以通过 /vote 手动参与，也可以在投票中心恢复自动弹窗。", NamedTextColor.GRAY), 250));

        ActionButton yes = button(player, "lime_dye", "确定", null, 100, response -> confirmOptOut(player));
        ActionButton no = button(player, "barrier", "取消", null, 100, response ->
                FoliaScheduler.runEntityDelayed(plugin, player, () -> {
                    if (player.isOnline()) {
                        showVoteDialog(player, vote, existing, preselected, null, false);
                    }
                }, 1));

        DialogBase base = base(Component.text("永久关闭投票", NamedTextColor.RED), body, List.of());
        show(player, build(base, DialogType.confirmation(yes, no)));
    }

    private void confirmOptOut(Player player) {
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                optOutService.add(uuid, playerName);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("已永久关闭投票自动弹窗，你仍可通过 /vote 手动参与，也可在投票中心恢复。",
                                NamedTextColor.GREEN));
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "保存永久关闭状态失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "操作失败", "无法保存永久关闭状态，请稍后再试。");
                    }
                });
            }
        });
    }

    private void openAnonymousSide(Player player, Vote vote, Ballot existing, boolean optedOut) {
        FoliaScheduler.runEntityDelayed(plugin, player, () -> {
            if (player.isOnline()) {
                showAnonymousSide(player, vote, existing, optedOut);
            }
        }, 1);
    }

    private void showAnonymousSide(Player player, Vote vote, Ballot existing, boolean optedOut) {
        VoteOption red = vote.redOption();
        VoteOption blue = vote.blueOption();
        if (red == null || blue == null) {
            showErrorDialog(player, "投票数据异常", "红蓝方选项缺失，请联系管理员检查投票。");
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("匿名投票不会在网页统计中显示你的 ID。", NamedTextColor.GRAY), 250));
        body.add(DialogBody.plainMessage(Component.text("请选择你的立场。", NamedTextColor.WHITE), 250));

        List<ActionButton> actions = new ArrayList<>();
        actions.add(button(player, "red_dye", "匿名红方", null, 110,
                response -> submitSide(player, vote, red.id(), true)));
        actions.add(button(player, "blue_dye", "匿名蓝方", null, 110,
                response -> submitSide(player, vote, blue.id(), true)));
        ActionButton back = button(player, "barrier", "返回", null, 100, response ->
                FoliaScheduler.runEntityDelayed(plugin, player, () -> {
                    if (player.isOnline()) {
                        showVoteDialog(player, vote, existing, Set.of(), null, optedOut);
                    }
                }, 1));

        DialogBase base = base(Component.text("匿名投票", NamedTextColor.GOLD), body, List.of());
        show(player, build(base, DialogType.multiAction(actions, back, 1)));
    }

    private void showCenter(Player player, List<VoteCenterEntry> entries, int page, boolean optedOut) {
        int pageSize = plugin.getSettings().pageSize;
        int totalPages = Math.max(1, (entries.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int start = safePage * pageSize;
        int end = Math.min(start + pageSize, entries.size());
        int activeCount = (int) entries.stream().filter(entry -> entry.vote().isActive()).count();
        int closedCount = entries.size() - activeCount;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
                "第 " + (safePage + 1) + "/" + totalPages + " 页 · 进行中 " + activeCount + " · 已结束 " + closedCount,
                NamedTextColor.GRAY), 250));
        if (optedOut) {
            body.add(DialogBody.plainMessage(Component.text(
                    "你已永久关闭自动弹窗，可在下方点击“恢复弹窗”重新开启。", NamedTextColor.YELLOW), 250));
        }

        if (entries.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("暂无投票。", NamedTextColor.GRAY), 250));
        } else {
            for (int i = start; i < end; i++) {
                VoteCenterEntry entry = entries.get(i);
                Vote vote = entry.vote();
                int index = i + 1;
                Component line = Component.text(index + ". ", NamedTextColor.GRAY)
                        .append(Component.text(vote.isActive() ? "[进行中] " : "[已结束] ",
                                vote.isActive() ? NamedTextColor.GREEN : NamedTextColor.GRAY))
                        .append(TextUtil.text(vote.title(), vote.colorCodes(), NamedTextColor.WHITE))
                        .append(Component.text("  " + centerDate(vote), NamedTextColor.GRAY));
                if (vote.isActive()) {
                    line = line.append(Component.text("  " + centerStatus(entry), NamedTextColor.YELLOW));
                }
                body.add(DialogBody.plainMessage(line, 250));
            }
            body.add(DialogBody.plainMessage(Component.text("点击底部数字进入对应投票。", NamedTextColor.GRAY), 250));
        }

        List<ActionButton> actions = new ArrayList<>();
        for (int i = start; i < end; i++) {
            VoteCenterEntry entry = entries.get(i);
            int index = i + 1;
            actions.add(button(player, "paper", String.valueOf(index), entry.vote().title(), 80,
                    response -> handleCenterEntry(player, entry)));
        }
        if (safePage > 0) {
            actions.add(button(player, "arrow", "上一页", null, 100,
                    response -> openVoteCenter(player, safePage - 1)));
        }
        if (safePage < totalPages - 1) {
            actions.add(button(player, "arrow", "下一页", null, 100,
                    response -> openVoteCenter(player, safePage + 1)));
        }
        if (optedOut) {
            actions.add(button(player, "clock", "恢复弹窗", "恢复后，新投票会再次自动弹出", 100,
                    response -> restoreOptOut(player, safePage)));
        }
        ActionButton close = button(player, "barrier", "关闭", null, 120,
                response -> FoliaScheduler.runEntity(plugin, player, player::closeDialog));

        DialogBase base = base(Component.text("投票中心", NamedTextColor.GOLD), body, List.of());
        if (actions.isEmpty()) {
            show(player, build(base, DialogType.notice(close)));
        } else {
            int columns = actions.size() <= 1 ? 1 : 3;
            show(player, build(base, DialogType.multiAction(actions, close, columns)));
        }
    }

    private void restoreOptOut(Player player, int page) {
        UUID uuid = player.getUniqueId();
        FoliaScheduler.runAsync(plugin, () -> {
            try {
                optOutService.remove(uuid);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Component.text("已恢复自动投票弹窗。", NamedTextColor.GREEN));
                        openVoteCenter(player, page);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "恢复自动投票弹窗失败", e);
                FoliaScheduler.runEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        showErrorDialog(player, "恢复失败", "无法恢复自动投票弹窗，请稍后再试。");
                    }
                });
            }
        });
    }

    private void handleCenterEntry(Player player, VoteCenterEntry entry) {
        if (entry.canVote()) {
            Set<Long> preselected = entry.ballot() != null && !entry.ballot().abstained()
                    ? new LinkedHashSet<>(entry.ballot().optionIds())
                    : Set.of();
            FoliaScheduler.runEntityDelayed(plugin, player, () -> {
                if (player.isOnline()) {
                    showVoteDialog(player, entry.vote(), entry.ballot(), preselected, null, entry.optedOut());
                }
            }, 1);
        } else {
            String note = entry.vote().isActive() ? "你已投票，本投票不允许改票" : null;
            openResult(player, entry.vote().id(), note);
        }
    }

    private void showResultDialog(Player player, VoteStats stats, Set<Long> playerChoice,
                                  boolean playerAnonymous, String note) {
        if (!player.isOnline()) {
            return;
        }
        Vote vote = stats.vote();
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                TextUtil.text(vote.title(), vote.colorCodes(), NamedTextColor.GOLD).decorate(TextDecoration.BOLD), 250));

        String status;
        if (vote.isActive()) {
            status = "进行中";
            if (vote.endAt() != null) {
                status += " · 截止 " + TextUtil.formatTime(vote.endAt());
            }
        } else {
            status = "已结束";
            if (vote.closedAt() != null) {
                status += " · 结束 " + TextUtil.formatTime(vote.closedAt());
            }
        }
        body.add(DialogBody.plainMessage(Component.text("状态：" + status, NamedTextColor.GRAY), 250));

        if (note != null && !note.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(note, NamedTextColor.YELLOW), 250));
        }

        body.add(DialogBody.plainMessage(Component.text(
                "参与人数：" + stats.participants()
                        + "    有效投票：" + stats.voters()
                        + "    弃权：" + stats.abstainCount(),
                NamedTextColor.WHITE), 250));
        if (stats.anonymousCount() > 0) {
            body.add(DialogBody.plainMessage(Component.text("匿名票：" + stats.anonymousCount(), NamedTextColor.GRAY), 250));
        }

        for (VoteOption option : vote.options()) {
            int count = stats.countFor(option.id());
            double percentage = stats.percentageFor(option.id());
            Component line = Component.text(option.label() + "：", NamedTextColor.WHITE)
                    .append(Component.text(count + " 票  " + TextUtil.formatPercent(percentage), NamedTextColor.GRAY))
                    .append(Component.text("  " + TextUtil.bar(percentage), NamedTextColor.BLUE));
            body.add(DialogBody.plainMessage(line, 250));
        }

        if (vote.type() == VoteType.MULTI) {
            body.add(DialogBody.plainMessage(Component.text("多选票数可能大于参与人数。", NamedTextColor.GRAY), 250));
        }

        if (playerChoice != null && !playerChoice.isEmpty()) {
            String labels = playerChoice.stream()
                    .map(vote::optionById)
                    .filter(Objects::nonNull)
                    .map(VoteOption::label)
                    .collect(Collectors.joining("、"));
            if (!labels.isEmpty()) {
                body.add(DialogBody.plainMessage(Component.text(
                        "你的选择：" + labels + (playerAnonymous ? "（匿名）" : ""), NamedTextColor.YELLOW), 250));
            }
        }

        ActionButton close = button(player, "barrier", "关闭", null, 120,
                response -> FoliaScheduler.runEntity(plugin, player, player::closeDialog));
        DialogBase base = base(Component.text("投票详情", NamedTextColor.GOLD), body, List.of());
        show(player, build(base, DialogType.notice(close)));
    }

    private void showErrorDialog(Player player, String title, String message) {
        if (!player.isOnline()) {
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(message, NamedTextColor.RED), 250));
        ActionButton close = button(player, "barrier", "关闭", null, 120,
                response -> FoliaScheduler.runEntity(plugin, player, player::closeDialog));
        DialogBase base = base(Component.text(title, NamedTextColor.GOLD), body, List.of());
        show(player, build(base, DialogType.notice(close)));
    }

    private Set<Long> readSelected(Vote vote, DialogResponseView response) {
        Set<Long> selected = new LinkedHashSet<>();
        for (VoteOption option : vote.options()) {
            if (Boolean.TRUE.equals(response.getBoolean("opt_" + option.id()))) {
                selected.add(option.id());
            }
        }
        return selected;
    }

    private ActionButton button(Player player, String iconItem, String label, String tooltip, int width,
                                Consumer<DialogResponseView> callback) {
        Component labelComponent = Component.object(ObjectContents.sprite(
                Key.key("minecraft:items"),
                Key.key("minecraft:item/" + iconItem)
        )).append(Component.text(" " + label));
        ActionButton.Builder builder = ActionButton.builder(labelComponent);
        if (tooltip != null && !tooltip.isBlank()) {
            builder.tooltip(Component.text(tooltip));
        }
        builder.width(width);
        builder.action(customAction(player, callback));
        return builder.build();
    }

    private DialogAction customAction(Player player, Consumer<DialogResponseView> callback) {
        return DialogAction.customClick((response, audience) -> {
            if (!player.isOnline()) {
                return;
            }
            if (audience instanceof Player clicker && !clicker.getUniqueId().equals(player.getUniqueId())) {
                return;
            }
            callback.accept(response);
        }, clickOptions);
    }

    private Dialog build(DialogBase base, DialogType type) {
        return Dialog.create(factory -> {
            DialogRegistryEntry.Builder builder = factory.empty();
            builder.base(base);
            builder.type(type);
        });
    }

    private DialogBase base(Component title, List<DialogBody> body, List<DialogInput> inputs) {
        return DialogBase.builder(title)
                .externalTitle(Component.text("投票"))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(body)
                .inputs(inputs)
                .build();
    }

    private void show(Player player, Dialog dialog) {
        if (player.isOnline()) {
            player.showDialog(dialog);
        }
    }

    private String centerDate(Vote vote) {
        if (vote.isActive()) {
            return vote.endAt() == null ? "无截止" : "截止 " + TextUtil.formatShortTime(vote.endAt());
        }
        return vote.closedAt() == null ? "已结束" : "结束 " + TextUtil.formatShortTime(vote.closedAt());
    }

    private String centerStatus(VoteCenterEntry entry) {
        if (entry.ballot() == null) {
            return entry.optedOut() ? "未投 · 已永久关闭" : "未投";
        }
        String status;
        if (entry.ballot().abstained()) {
            status = "已弃权 · 可重投";
        } else if (entry.ballot().anonymous()) {
            status = "已匿名投票";
        } else {
            status = "已投票";
        }
        if (entry.optedOut()) {
            status += " · 已永久关闭";
        }
        if (!entry.ballot().abstained()) {
            status += entry.vote().allowRevote() ? " · 可改票" : " · 不可改票";
        }
        return status;
    }

    private Set<Long> choiceOf(Ballot ballot) {
        if (ballot == null || ballot.abstained()) {
            return Set.of();
        }
        return new LinkedHashSet<>(ballot.optionIds());
    }
}
