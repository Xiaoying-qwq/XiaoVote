package com.xiaoying.xiaovote.service;

import com.xiaoying.xiaovote.XiaoVotePlugin;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class DeadlineTask {

    private final XiaoVotePlugin plugin;
    private final VoteService voteService;
    private ScheduledTask task;

    public DeadlineTask(XiaoVotePlugin plugin, VoteService voteService) {
        this.plugin = plugin;
        this.voteService = voteService;
        this.task = plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin, scheduledTask -> {
            try {
                int closed = voteService.closeExpired();
                if (closed > 0) {
                    plugin.getLogger().info("已自动结束 " + closed + " 个到期投票");
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "自动结束到期投票失败", e);
            }
        }, 1L, 30L, TimeUnit.SECONDS);
    }

    public void cancel() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
