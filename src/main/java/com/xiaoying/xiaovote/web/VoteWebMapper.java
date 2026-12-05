package com.xiaoying.xiaovote.web;

import com.xiaoying.xiaovote.db.model.Ballot;
import com.xiaoying.xiaovote.db.model.OptOut;
import com.xiaoying.xiaovote.db.model.Vote;
import com.xiaoying.xiaovote.db.model.VoteOption;
import com.xiaoying.xiaovote.db.model.VoteStats;
import com.xiaoying.xiaovote.web.dto.BallotView;
import com.xiaoying.xiaovote.web.dto.OptOutView;
import com.xiaoying.xiaovote.web.dto.OptionStat;
import com.xiaoying.xiaovote.web.dto.VoteDetail;
import com.xiaoying.xiaovote.web.dto.VoteSummary;

import java.util.ArrayList;
import java.util.List;

public final class VoteWebMapper {

    private VoteWebMapper() {
    }

    public static VoteSummary summary(VoteStats stats) {
        Vote vote = stats.vote();
        return new VoteSummary(
                vote.id(),
                vote.title(),
                vote.type().name(),
                vote.status().name(),
                vote.allowAnonymous(),
                vote.allowRevote(),
                vote.colorCodes(),
                vote.options().size(),
                vote.createdAt(),
                vote.publishedAt(),
                vote.endAt(),
                vote.closedAt(),
                stats.participants(),
                stats.voters(),
                stats.abstainCount(),
                stats.anonymousCount()
        );
    }

    public static VoteDetail detail(VoteStats stats) {
        Vote vote = stats.vote();
        List<OptionStat> options = new ArrayList<>();
        for (VoteOption option : vote.options()) {
            options.add(new OptionStat(
                    option.id(),
                    option.label(),
                    stats.countFor(option.id()),
                    round(stats.percentageFor(option.id()))
            ));
        }

        List<BallotView> ballots = new ArrayList<>();
        for (Ballot ballot : stats.ballots()) {
            if (ballot.anonymous()) {
                continue;
            }
            ballots.add(new BallotView(
                    ballot.playerUuid().toString(),
                    ballot.playerName(),
                    false,
                    ballot.abstained(),
                    ballot.optionIds(),
                    ballot.createdAt()
            ));
        }

        return new VoteDetail(
                vote.id(),
                vote.title(),
                vote.body(),
                vote.type().name(),
                vote.status().name(),
                vote.allowAnonymous(),
                vote.allowRevote(),
                vote.colorCodes(),
                vote.redText(),
                vote.blueText(),
                vote.createdAt(),
                vote.publishedAt(),
                vote.endAt(),
                vote.closedAt(),
                options,
                stats.participants(),
                stats.voters(),
                stats.abstainCount(),
                stats.anonymousCount(),
                ballots
        );
    }

    public static OptOutView optOut(OptOut optOut) {
        return new OptOutView(optOut.playerUuid().toString(), optOut.playerName(), optOut.createdAt());
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
