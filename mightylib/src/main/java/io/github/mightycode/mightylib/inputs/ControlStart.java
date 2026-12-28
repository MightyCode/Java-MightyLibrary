package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * The inputs kept from the last run against the game of now: its next version may give one of them to a new action, forbid
 * it or impose it. The same rules as a choice, without the player: their choice stays when the other action can take
 * another input, else the group goes back to its defaults. Two choices of the player that meet (a file changed by hand)
 * are left as they are.
 *
 * First every group that goes back to its defaults, then the exchanges: an input is only given in exchange for a choice
 * that stays. An exchange gives a free input: it makes no other group go back.
 */
final class ControlStart {
    private final ControlBoard board;
    private final List<ControlMember> members;
    // The groups whose inputs are the choice of the player, not those of the game nor received in exchange
    private final Map<ControlMember, Set<InputGroup>> chosen = new LinkedHashMap<>();

    private ControlStart(ControlBoard board, List<ControlMember> members) {
        this.board = board;
        this.members = members;
    }

    // Changes the board
    static void Settle(ControlBoard board, List<ControlMember> members) {
        new ControlStart(board, members).settle();
    }

    private void settle() {
        int count = 0;
        for (ControlMember member : members) {
            Set<InputGroup> groups = new HashSet<>();
            for (InputGroup group : member.groups) {
                if (member.remappable && board.isChanged(member, group))
                    groups.add(group);
            }
            chosen.put(member, groups);
            count += groups.size();
        }

        for (ControlMember member : members) {
            for (InputGroup group : member.groups)
                checkAlone(member, group);
        }
        // Each round but the last one gives groups back to their defaults, which others may have taken
        boolean again = true;
        for (int round = 0; again && round <= count; ++round) {
            again = false;
            for (ControlMember member : members) {
                for (InputGroup group : member.groups)
                    again |= checkRefused(member, group);
            }
        }
        for (ControlMember member : members) {
            for (InputGroup group : member.groups)
                checkExchanged(member, group);
        }
    }

    private boolean isChosen(ControlMember member, InputGroup group) { return chosen.get(member).contains(group); }

    private void giveBack(ControlMember member, InputGroup group, String reason) {
        Logger.Info(Logger.CATEGORY_INPUT, "The inputs chosen for " + member + " in " + group + " are its defaults again: "
                + reason);
        board.set(member, group, member.changeable(group));
        chosen.get(member).remove(group);
    }

    private void checkAlone(ControlMember member, InputGroup group) {
        if (!isChosen(member, group))
            return;
        for (String key : board.keys(member, group)) {
            if (member.isForbidden(key)) {
                giveBack(member, group, key + " is forbidden now");
                return;
            }
        }
        if (!board.hasEnough(member, group))
            giveBack(member, group, "it had none left");
    }

    // Those that have the key of a choice by the game alone, and neither share it nor may have it at the same time
    private List<ControlBoard.Holder> meeting(ControlMember member, InputGroup group, String key) {
        List<ControlBoard.Holder> meeting = new ArrayList<>();
        for (ControlBoard.Holder holder : board.holders(key)) {
            boolean isOfPlayer = !holder.isFixed && isChosen(holder.member, holder.group);
            boolean isShared = holder.member != member && holder.member.shares(holder.isFixed);
            if (!isOfPlayer && !isShared && !ControlBoard.CanBothHave(key, member, group, holder))
                meeting.add(holder);
        }
        return meeting;
    }

    // True when the group went back to its defaults
    private boolean checkRefused(ControlMember member, InputGroup group) {
        if (!isChosen(member, group))
            return false;
        for (String key : board.keys(member, group)) {
            for (ControlBoard.Holder holder : meeting(member, group, key)) {
                if (holder.isFixed || (holder.member != member && holder.member.rule() == EConflictRule.REFUSE)) {
                    giveBack(member, group, key + " is that of " + holder.member + " now");
                    return true;
                }
            }
        }
        return false;
    }

    private void checkExchanged(ControlMember member, InputGroup group) {
        if (!isChosen(member, group))
            return;
        for (String key : board.keys(member, group)) {
            for (ControlBoard.Holder holder : meeting(member, group, key))
                exchange(member, group, key, holder);
        }
    }

    // The holder, that the player did not touch, gets the first default the other one left that it can have
    private void exchange(ControlMember member, InputGroup group, String key, ControlBoard.Holder holder) {
        for (String left : member.changeable(group)) {
            List<String> keys = new ArrayList<>(board.keys(holder.member, holder.group));
            if (board.keys(member, group).contains(left) || keys.contains(left)
                    || holder.member.fixed(holder.group).contains(left)
                    || !board.isFree(left, holder.member, holder.group))
                continue;

            keys.set(keys.indexOf(key), left);
            board.set(holder.member, holder.group, keys);
            Logger.Info(Logger.CATEGORY_INPUT, holder.member + " has " + left + " instead of " + key
                    + ", that the player chose for " + member);
            return;
        }
    }
}
