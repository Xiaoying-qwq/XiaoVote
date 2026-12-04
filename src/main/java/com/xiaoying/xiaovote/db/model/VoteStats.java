package com.xiaoying.xiaovote.db.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record VoteStats(
        Vote vote,
        List<Ballot> ballots,
        int participants,
        int voters,
        int abstainCount,
        int anonymousCount,
        Map<Long, Integer> optionCounts
) {

    public VoteStats {
        ballots = ballots == null ? List.of() : List.copyOf(ballots);
        optionCounts = optionCounts == null ? Map.of() : Map.copyOf(optionCounts);
    }

    public static VoteStats of(Vote vote, List<Ballot> ballots) {
        int voters = 0;
        int abstain = 0;
        int anonymous = 0;
        Map<Long, Integer> counts = new HashMap<>();
        for (Ballot ballot : ballots) {
            if (ballot.abstained()) {
                abstain++;
            } else {
                voters++;
            }
            if (ballot.anonymous()) {
                anonymous++;
            }
            for (Long optionId : ballot.optionIds()) {
                counts.merge(optionId, 1, Integer::sum);
            }
        }
        return new VoteStats(vote, ballots, ballots.size(), voters, abstain, anonymous, counts);
    }

    public int countFor(long optionId) {
        return optionCounts.getOrDefault(optionId, 0);
    }

    public double percentageFor(long optionId) {
        if (voters <= 0) {
            return 0.0;
        }
        return countFor(optionId) * 100.0 / voters;
    }

    public Ballot ballotOf(UUID uuid) {
        for (Ballot ballot : ballots) {
            if (ballot.playerUuid().equals(uuid)) {
                return ballot;
            }
        }
        return null;
    }
}
