package com.xiaoying.xiaovote.web.dto;

import java.util.List;

public record Overview(
        int totalVotes,
        int draftVotes,
        int activeVotes,
        int closedVotes,
        int totalBallots,
        int totalOptOuts,
        int knownPlayers,
        List<VoteSummary> recentVotes
) {
}
