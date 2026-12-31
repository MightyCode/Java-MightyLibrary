package io.github.mightycode.mightylib.inputs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Which action has which input at a moment, and the rules of a choice. A choice is worked out on a copy: it changes
 * nothing by itself. Every scheme is on the same keyboard: they are compared together, the gamepads apart since their
 * inputs have other names, and those of a player apart from those of another one (InputGroup.sharesDevices).
 *
 * The rule of a conflict is that of the action that has the input. A swap never makes another conflict: the choice is
 * refused rather than passed on from action to action.
 */
final class ControlBoard {
    // An input held by a member in a group. The fixed ones are never given
    static final class Holder {
        final ControlMember member;
        final InputGroup group;
        final boolean isFixed;

        private Holder(ControlMember member, InputGroup group, boolean isFixed) {
            this.member = member;
            this.group = group;
            this.isFixed = isFixed;
        }

        private boolean isSlot(ControlMember otherMember, InputGroup otherGroup) {
            return member == otherMember && group.equals(otherGroup);
        }
    }

    // What a choice would do: the board it leaves (the same one unless it is done) and the others it concerns
    static final class Outcome {
        final EControlStatus status;
        final ControlBoard board;
        // The key each of them had, then has (null: none)
        final List<Exchange> others;

        private Outcome(EControlStatus status, ControlBoard board, List<Exchange> others) {
            this.status = status;
            this.board = board;
            this.others = others;
        }
    }

    static final class Exchange {
        final Holder holder;
        final String key;
        // What the action that chooses leaves, null for nothing
        final String offered;
        // What the holder has now in place of its key: the key itself when it keeps it
        String received;
        // Why it keeps its key while others gave theirs (reset), null otherwise
        EControlStatus refusal;

        private Exchange(Holder holder, String key, String offered) {
            this.holder = holder;
            this.key = key;
            this.offered = offered;
            received = key;
        }
    }

    private final List<ControlMember> members;
    // The inputs of the groups the player changed, without the fixed ones; the others have the defaults
    private final Map<ControlMember, Map<InputGroup, List<String>>> changed;

    ControlBoard(List<ControlMember> members) {
        this(members, new HashMap<>());
    }

    private ControlBoard(List<ControlMember> members, Map<ControlMember, Map<InputGroup, List<String>>> changed) {
        this.members = members;
        this.changed = changed;
    }

    ControlBoard copy() {
        Map<ControlMember, Map<InputGroup, List<String>>> copy = new HashMap<>();
        changed.forEach((member, groups) -> copy.put(member, new LinkedHashMap<>(groups)));
        return new ControlBoard(members, copy);
    }

    // The keys the player may change, in their order
    List<String> keys(ControlMember member, InputGroup group) {
        List<String> keys = changed.getOrDefault(member, Map.of()).get(group);
        return keys == null ? member.changeable(group) : keys;
    }

    // A group back to its defaults is no longer changed
    void set(ControlMember member, InputGroup group, List<String> keys) {
        Map<InputGroup, List<String>> groups = changed.computeIfAbsent(member, each -> new LinkedHashMap<>());
        if (keys.equals(member.changeable(group)))
            groups.remove(group);
        else
            groups.put(group, List.copyOf(keys));
    }

    boolean isChanged(ControlMember member, InputGroup group) {
        return changed.getOrDefault(member, Map.of()).containsKey(group);
    }

    // The game gives it an input there: one is left at least
    boolean hasEnough(ControlMember member, InputGroup group) {
        return !member.needsOne(group) || !keys(member, group).isEmpty() || !member.fixed(group).isEmpty();
    }

    List<Holder> holders(String key) {
        List<Holder> holders = new ArrayList<>();
        for (ControlMember member : members) {
            member.fixed.forEach((group, keys) -> {
                if (keys.contains(key))
                    holders.add(new Holder(member, group, true));
            });
            for (InputGroup group : member.remappable ? member.groups : List.<InputGroup>of()) {
                if (keys(member, group).contains(key))
                    holders.add(new Holder(member, group, false));
            }
        }
        return holders;
    }

    // Whatever their rules: on the gamepads of two players, never used at the same time, or together on this input in
    // the defaults of the game
    static boolean CanBothHave(String key, ControlMember member, InputGroup group, Holder other) {
        if (!group.sharesDevices(other.group))
            return true;
        if (member == other.member)
            return member.isDefault(group, key) && member.isDefault(other.group, key);
        return !member.meets(other.member) || (member.isDefault(key) && other.member.isDefault(key));
    }

    private static boolean AreAccepted(String key, Holder first, Holder second) {
        if (CanBothHave(key, first.member, first.group, second))
            return true;
        return first.member != second.member
                && (first.member.shares(first.isFixed) || second.member.shares(second.isFixed));
    }

    // Those that have the key though another holder may not have it at the same time
    List<Holder> conflicting(String key) {
        List<Holder> holders = holders(key);
        List<Holder> result = new ArrayList<>();
        for (Holder holder : holders) {
            for (Holder other : holders) {
                if (other != holder && !AreAccepted(key, holder, other)) {
                    result.add(holder);
                    break;
                }
            }
        }
        return result;
    }

    // Whether the member can have this key in the group: not forbidden to it, and no conflict with those who have it
    boolean isFree(String key, ControlMember member, InputGroup group) {
        if (member.isForbidden(key))
            return false;
        Holder asking = new Holder(member, group, false);
        for (Holder holder : holders(key)) {
            if (!holder.isSlot(member, group) && !AreAccepted(key, asking, holder))
                return false;
        }
        return true;
    }

    // ---- A choice ----

    /*
     * These inputs for groups of an action: a choice, a removal or the defaults given back. Each input it gets is asked
     * to those who have it; the inputs it leaves are offered in exchange, the one of the same place first. An input that
     * goes from one of these groups to another is neither gained nor left.
     */
    Outcome move(ControlMember member, Map<InputGroup, List<String>> targets) {
        return move(member, targets, Set.of(), Set.of());
    }

    // giving: those that let their inputs go whatever their rule. unsettled: those that may have, meanwhile, no input or
    // the one of another
    private Outcome move(ControlMember member, Map<InputGroup, List<String>> targets, Set<ControlMember> giving,
                         Set<ControlMember> unsettled) {
        ControlBoard next = copy();
        targets.forEach((group, keys) -> next.set(member, group, keys));
        List<Exchange> swaps = new ArrayList<>();
        List<Exchange> shared = new ArrayList<>();
        List<Exchange> refusing = new ArrayList<>();
        EControlStatus refusal = null;

        for (Map.Entry<InputGroup, Map<String, String>> ofGroup : offers(member, targets).entrySet()) {
            InputGroup group = ofGroup.getKey();
            for (Map.Entry<String, String> offer : ofGroup.getValue().entrySet()) {
                String key = offer.getKey();
                if (member.isForbidden(key))
                    return new Outcome(EControlStatus.FORBIDDEN, this, List.of());

                for (Holder holder : holders(key)) {
                    // Its own inputs in these groups are the ones that change
                    if (holder.member == member && !holder.isFixed && targets.containsKey(holder.group))
                        continue;
                    if (CanBothHave(key, member, group, holder))
                        continue;

                    Exchange exchange = new Exchange(holder, key, offer.getValue());
                    EControlStatus answer = answer(member, holder, giving);
                    if (answer != null) {
                        AddOnce(refusing, exchange);
                        refusal = refusal == null ? answer : refusal;
                    } else if (holder.member != member && holder.member.shares(holder.isFixed)) {
                        AddOnce(shared, exchange);
                    } else {
                        AddOnce(swaps, exchange);
                    }
                }
            }
        }
        if (refusal != null)
            return new Outcome(refusal, this, refusing);

        for (InputGroup group : targets.keySet()) {
            if (!next.hasEnough(member, group))
                return new Outcome(EControlStatus.ONLY_INPUT, this, List.of());
        }
        for (Exchange swap : swaps) {
            if (!next.give(swap) && !unsettled.contains(swap.holder.member))
                return new Outcome(EControlStatus.ONLY_INPUT, this, List.of(new Exchange(swap.holder, swap.key, null)));
        }
        // Once every exchange is done: the one that receives may meet another one that does
        for (Exchange swap : swaps) {
            if (swap.received != null && !unsettled.contains(swap.holder.member)
                    && !next.isFree(swap.received, swap.holder.member, swap.holder.group))
                return new Outcome(EControlStatus.NO_SWAP, this,
                        List.of(new Exchange(swap.holder, swap.key, swap.offered)));
        }
        List<Exchange> others = new ArrayList<>(swaps);
        others.addAll(shared);
        return new Outcome(EControlStatus.DONE, next, others);
    }

    // Two groups given back at once may ask for the same key (a default of both halves of a keyboard): it is taken once,
    // for an input left in exchange if there is one
    private static void AddOnce(List<Exchange> exchanges, Exchange added) {
        for (int i = 0; i < exchanges.size(); ++i) {
            Exchange exchange = exchanges.get(i);
            if (exchange.key.equals(added.key) && exchange.holder.isFixed == added.holder.isFixed
                    && exchange.holder.isSlot(added.holder.member, added.holder.group)) {
                if (exchange.offered == null)
                    exchanges.set(i, added);
                return;
            }
        }
        exchanges.add(added);
    }

    // Null when the holder lets the key go, or shares it. Between two groups of one action, the two places are exchanged
    private static EControlStatus answer(ControlMember member, Holder holder, Set<ControlMember> giving) {
        if (holder.isFixed)
            return holder.member != member && holder.member.shares(true) ? null : EControlStatus.FIXED;
        return holder.member != member && holder.member.rule() == EConflictRule.REFUSE && !giving.contains(holder.member)
                ? EControlStatus.REFUSED : null;
    }

    // By group, each key gained and the one left in exchange (null: none): that of the same place, else the first one left
    // in the group, else in another of these groups on the same devices
    private Map<InputGroup, Map<String, String>> offers(ControlMember member, Map<InputGroup, List<String>> targets) {
        Map<InputGroup, Map<String, String>> offers = new LinkedHashMap<>();
        Map<InputGroup, List<String>> leftByGroup = new LinkedHashMap<>();
        targets.forEach((group, target) -> {
            // Those of the groups on the same devices
            Set<String> before = new HashSet<>();
            Set<String> after = new HashSet<>();
            targets.forEach((other, others) -> {
                if (group.sharesDevices(other)) {
                    before.addAll(keys(member, other));
                    after.addAll(others);
                }
            });
            List<String> current = keys(member, group);
            List<String> left = new ArrayList<>(current);
            left.removeAll(after);
            Map<String, String> gained = new LinkedHashMap<>();
            for (int place = 0; place < target.size(); ++place) {
                if (!before.contains(target.get(place))) {
                    String samePlace = place < current.size() ? current.get(place) : null;
                    gained.put(target.get(place), left.remove(samePlace) ? samePlace : null);
                }
            }
            OfferFirst(gained, left);
            offers.put(group, gained);
            leftByGroup.put(group, left);
        });
        offers.forEach((group, gained) -> leftByGroup.forEach((other, left) -> {
            if (group.sharesDevices(other))
                OfferFirst(gained, left);
        }));
        return offers;
    }

    private static void OfferFirst(Map<String, String> gained, List<String> left) {
        for (Map.Entry<String, String> offer : gained.entrySet()) {
            if (offer.getValue() == null && !left.isEmpty())
                offer.setValue(left.remove(0));
        }
    }

    // The holder has the offered key in place of its own, or one less; false when it must keep one
    private boolean give(Exchange swap) {
        ControlMember member = swap.holder.member;
        InputGroup group = swap.holder.group;
        List<String> keys = new ArrayList<>(keys(member, group));
        int place = keys.indexOf(swap.key);
        if (swap.offered == null || keys.contains(swap.offered) || member.fixed(group).contains(swap.offered))
            keys.remove(place);
        else
            keys.set(place, swap.offered);
        set(member, group, keys);
        swap.received = swap.offered;
        return hasEnough(member, group);
    }

    // ---- The defaults of several actions ----

    // Groups of a member to give back to their defaults together
    private static final class Asking {
        final ControlMember member;
        final List<InputGroup> groups;

        private Asking(ControlMember member, List<InputGroup> groups) {
            this.member = member;
            this.groups = groups;
        }
    }

    /*
     * One member after the other, on the same board. Those asked for may be without input or in conflict until their own
     * turn: they never block each other, so that all of them together end as if no rule applied. As this only holds if
     * each of them has its turn, those someone else prevents are taken out and everything starts again without them; they
     * are asked for last, each as a choice of the player.
     */
    Outcome reset(Set<ControlMember> members) {
        List<Asking> asked = new ArrayList<>();
        for (ControlMember member : members) {
            if (!defaultsToGive(member, member.groups).isEmpty())
                asked.add(new Asking(member, member.groups));
        }
        if (asked.isEmpty())
            return new Outcome(EControlStatus.UNCHANGED, this, List.of());

        List<Asking> together = new ArrayList<>(asked);
        List<Asking> apart = new ArrayList<>();
        List<Exchange> exchanges;
        ControlBoard board;
        List<Asking> prevented;
        do {
            Set<ControlMember> unsettled = new HashSet<>();
            for (Asking asking : together)
                unsettled.add(asking.member);
            exchanges = new ArrayList<>();
            prevented = new ArrayList<>(together);
            board = giveBack(prevented, members, unsettled, exchanges);
            together.removeAll(prevented);
            apart.addAll(prevented);
        } while (!prevented.isEmpty());

        board = board.giveBack(apart, members, Set.of(), exchanges);
        List<Asking> byGroup = new ArrayList<>();
        for (Asking asking : apart) {
            for (InputGroup group : asking.groups)
                byGroup.add(new Asking(asking.member, List.of(group)));
        }
        board = board.giveBack(byGroup, members, Set.of(), exchanges);

        ControlBoard result = board;
        exchanges.removeIf(exchange -> members.contains(exchange.holder.member)
                && !result.isChanged(exchange.holder.member, exchange.holder.group));
        List<Exchange> refusing = new ArrayList<>();
        EControlStatus refusal = null;
        for (Asking asking : byGroup) {
            Outcome refused = board.move(asking.member, board.defaultsToGive(asking.member, asking.groups), members,
                    Set.of());
            refusal = refusal == null ? refused.status : refusal;
            for (Exchange exchange : refused.others) {
                exchange.refusal = refused.status;
                AddOnce(refusing, exchange);
            }
        }
        exchanges.addAll(refusing);
        for (Asking asking : asked) {
            if (result.defaultsToGive(asking.member, asking.groups).size() < defaultsToGive(asking.member,
                    asking.groups).size())
                return new Outcome(EControlStatus.DONE, result, exchanges);
        }
        return new Outcome(refusal, this, exchanges);
    }

    // Those of the groups that do not have them
    private Map<InputGroup, List<String>> defaultsToGive(ControlMember member, List<InputGroup> groups) {
        Map<InputGroup, List<String>> targets = new LinkedHashMap<>();
        for (InputGroup group : groups) {
            if (isChanged(member, group))
                targets.put(group, member.changeable(group));
        }
        return targets;
    }

    // One refused may be possible after another one: until nothing moves. Leaves in the list those still refused
    private ControlBoard giveBack(List<Asking> asked, Set<ControlMember> giving, Set<ControlMember> unsettled,
                                  List<Exchange> exchanges) {
        ControlBoard board = this;
        int before;
        do {
            before = asked.size();
            for (Iterator<Asking> each = asked.iterator(); each.hasNext(); ) {
                Asking asking = each.next();
                Outcome outcome = board.move(asking.member, board.defaultsToGive(asking.member, asking.groups), giving,
                        unsettled);
                if (outcome.status == EControlStatus.DONE) {
                    board = outcome.board;
                    for (Exchange exchange : outcome.others)
                        Follow(exchanges, exchange);
                    each.remove();
                }
            }
        } while (asked.size() < before);
        return board;
    }

    // What a holder received may be asked too: it had the first key and has the last one
    private static void Follow(List<Exchange> exchanges, Exchange added) {
        for (Exchange exchange : exchanges) {
            if (!added.key.equals(exchange.received)
                    || !exchange.holder.isSlot(added.holder.member, added.holder.group))
                continue;
            exchange.received = added.received;
            if (exchange.key.equals(exchange.received) && !added.key.equals(added.received))
                exchanges.remove(exchange);
            return;
        }
        exchanges.add(added);
    }

    // The player's: every key someone changed has
    List<String> changedKeys() {
        List<String> keys = new ArrayList<>();
        for (ControlMember member : members) {
            for (List<String> ofGroup : changed.getOrDefault(member, Map.of()).values()) {
                for (String key : ofGroup) {
                    if (!keys.contains(key))
                        keys.add(key);
                }
            }
        }
        return keys;
    }
}
