package com.wasimaster.wmkeyboard.core.regex

import java.util.regex.Pattern

/** What a [GuardedPattern] caught. */
class GuardedMatch internal constructor(private val input: String, private val registers: IntArray, val groupCount: Int) {

    /** Where the match starts in its text, and where it ends. */
    val start: Int get() = registers[0]
    val end: Int get() = registers[1]

    /** The text of group [index], 0 for the whole match, or null when the group took no part. */
    fun group(index: Int): String? {
        val start = registers[index * 2]
        return if (start < 0) null else input.substring(start, registers[index * 2 + 1])
    }
}

/**
 * A compiled pattern that counts its own work, so it can be stopped on a phone.
 *
 * `java.util.regex` can't be. On Android its matcher copies the input to a
 * `String` and hands it to ICU's native code, with no time limit and no way to
 * interrupt it. `(a|a)*b` against 28 letters was still running after ten
 * seconds on stock ICU 78, the engine Android uses, on an M2 Mac.
 * Counting reads through a wrapping `CharSequence` works on the JVM only,
 * because on Android nothing reads through the wrapper.
 *
 * So the choices are made here: repeats, alternatives, groups, lookarounds and
 * backreferences become a small program, run by backtracking in the order
 * `java.util.regex` uses, so the same match wins and catches the same groups.
 * Two things bound it:
 *
 *  - **It never tries a dead end twice.** Coming back to the same instruction
 *    at the same place in the input can only fail the way it did the first
 *    time. That holds a match, or a search for one, to the size of the
 *    pattern times the length of the input, however many ways there are
 *    through it. What is inside an atomic group or a lookaround starts afresh
 *    each time it is reached, so those can cost more. A pattern with a
 *    backreference gets none of this: what a group caught decides what comes
 *    next, so a dead end for one way of getting there may not be one for
 *    another. In very long text, dead ends are forgotten as the memory for
 *    them runs out.
 *
 *    Backreferences also have one difference from ICU. Once a turn of a lazy
 *    loop takes up nothing, the loop ends here as a greedy one does, while ICU
 *    may go round again. It only shows when the loop holds a group that refers
 *    back to itself.
 *  - **Every step is counted**, questions to `java.util.regex` about single
 *    pieces ([Leaf]) included, and a match that runs out of its [StepBudget]
 *    throws [GuardedRegex.Runaway]. This bounds everything the first does not.
 *
 * Safe to use from several threads at once. A [Search] is not.
 */
class GuardedPattern internal constructor(
    private val ops: IntArray,
    private val xs: IntArray,
    private val ys: IntArray,
    /** For each instruction inside a loop whose turns can be empty, the register that says where the turn began. */
    private val marks: IntArray,
    /** For each register in [marks], the one of the loop around its loop, or [NO_MARK]. */
    private val outerMarks: IntArray,
    private val leaves: Array<Leaf>,
    private val groupCount: Int,
    private val registerCount: Int,
    private val remembers: Boolean,
    private val maxInput: Int,
    /** Every leaf that can take up the first character of a match, or null when that can't be told. */
    private val starts: List<Leaf>?,
    /** The numbers of the named groups, by name. */
    val groupNames: Map<String, Int>,
) {

    /** How many loops whose turns can be empty are inside one another, at most. */
    private val markDepth = marks.maxOf(::marksAround)

    private fun marksAround(mark: Int): Int {
        var depth = 0
        var m = mark
        while (m != NO_MARK) {
            depth++
            m = outerMarks[m]
        }
        return depth
    }

    /**
     * Matches the whole of [input], or returns null when it does not fit.
     * Input longer than the pattern was compiled for never fits.
     *
     * @throws GuardedRegex.Runaway when it takes more steps than [steps] has left.
     */
    fun match(input: String, steps: StepBudget): GuardedMatch? {
        if (input.length > maxInput) return null
        val run = Run(LeafInput(input, steps))
        return if (run.from(0, 0, input.length) < 0) null else run.result(0, input.length)
    }

    /** A search through [text], which takes its steps from [steps]. */
    fun search(text: String, steps: StepBudget): Search = Search(text, steps)

    /**
     * Whether a match that takes up anything can begin with [c], or with any
     * character past ASCII when [c] is null. It may say yes when none can.
     */
    internal fun canStartWith(c: Char?, steps: StepBudget): Boolean = starts == null || starts.any { it.canStartWith(c, steps) }

    /** The pattern ready for [GuardedScan] to try at one place of [input] after another. */
    internal fun probe(input: LeafInput): Probe = Probe(input)

    /** Where a match that starts right at a place ends. */
    internal inner class Probe(input: LeafInput) {

        private val run = Run(input)

        /** Where the match that starts right at [place] ends, or -1 when there is none. */
        fun endFrom(place: Int): Int {
            val end = run.from(0, place, -1)
            run.release()
            return end
        }
    }

    /**
     * Finds the pattern anywhere in a text. The calls throw
     * [GuardedRegex.Runaway] when the search is out of steps.
     */
    inner class Search internal constructor(private val text: String, steps: StepBudget) {

        private val input = LeafInput(text, steps)
        private val run = Run(input)
        private var next = 0

        /**
         * The next match, or null when there are no more. A match starts where
         * the one before it ended, or a character later when that was empty.
         */
        fun next(): GuardedMatch? {
            // What was tried before the last match may have led to it. Between
            // one start and the next, every dead end is still one.
            run.restart()
            var start = next
            while (start <= text.length) {
                val end = run.from(0, start, -1)
                if (end >= 0) {
                    input.lastEnd = end
                    next = if (end == start) after(start) else end
                    return run.result(start, end)
                }
                start = after(start)
            }
            next = start
            return null
        }

        /** The match that starts right at [start], or null. */
        fun startingAt(start: Int): GuardedMatch? {
            run.restart()
            input.lastEnd = start
            val end = run.from(0, start, -1)
            return if (end < 0) null else run.result(start, end)
        }

        private fun after(at: Int): Int = if (at < text.length) at + Character.charCount(text.codePointAt(at)) else at + 1
    }

    /**
     * Which instructions have been tried where, as one bit for each. In pages
     * of 64 places, made as the match gets to them, so that a short match in
     * a long text is quick to forget.
     */
    private inner class Memo(private val input: LeafInput) {

        private val pageSize = ops.size * (markDepth + 1)
        private val pages = arrayOfNulls<LongArray>(input.text.length / Long.SIZE_BITS + 1)
        private val used = ArrayList<Int>()
        private val spare = ArrayList<LongArray>()
        private val maxPages = maxOf(1, MAX_MEMO / pageSize)

        init {
            input.steps.spend(pages.size / CLEARED_PER_STEP)
        }

        /** Whether [slot] has not been tried at [at] before. It has been from now on. */
        fun isFresh(slot: Int, at: Int): Boolean {
            // With no memory left for it, a dead end may be tried again.
            val page = pages[at shr 6] ?: open(at shr 6) ?: return true
            val bit = 1L shl at
            if (page[slot] and bit != 0L) return false
            page[slot] = page[slot] or bit
            return true
        }

        private fun open(number: Int): LongArray? {
            if (used.size >= maxPages) clear()
            val page = spare.removeLastOrNullCompat() ?: if (input.reserve(pageSize)) LongArray(pageSize) else return null
            input.steps.spend(pageSize / CLEARED_PER_STEP)
            pages[number] = page
            used += number
            return page
        }

        fun clear() {
            input.steps.spend(used.size * (pageSize / CLEARED_PER_STEP))
            for (number in used) {
                val page = pages[number] ?: continue
                page.fill(0L)
                spare += page
                pages[number] = null
            }
            used.clear()
        }

        /** [clear], and gives back all but a little memory. */
        fun release() {
            clear()
            while (spare.size * pageSize > KEPT_MEMO) {
                spare.removeLastOrNullCompat()
                input.reserve(-pageSize)
            }
        }

        // `removeLast` on a Kotlin list compiles to Java 21's, which older Android has not got.
        private fun ArrayList<LongArray>.removeLastOrNullCompat(): LongArray? = if (isEmpty()) null else removeAt(size - 1)
    }

    private inner class Run(private val input: LeafInput) {

        private val registers = IntArray(registerCount) { -1 }

        /** The [Memo] of the pattern itself, then of the lookaround or atomic group inside it, and so on. */
        private val memos = ArrayList<Memo>()
        private var depth = 0

        /** Where the input ends for now. A lookbehind sees no further than where it stands. */
        private var limit = input.text.length

        /**
         * Pairs, newest last: an instruction and the place to try it at, or a
         * register (as -1 - its number) and the value to give back to it.
         */
        private var stack = IntArray(INITIAL_STACK)
        private var top = 0

        private fun push(a: Int, b: Int) {
            if (top + 2 > stack.size) {
                if (stack.size >= MAX_STACK) throw GuardedRegex.Runaway()
                stack = stack.copyOf(stack.size * 2)
            }
            stack[top++] = a
            stack[top++] = b
        }

        private fun set(register: Int, value: Int) {
            push(-1 - register, registers[register])
            registers[register] = value
        }

        /** Forgets the last match, and what was tried on the way to it. */
        fun restart() {
            top = 0
            registers.fill(-1)
            if (memos.isNotEmpty()) memos[0].clear()
        }

        /** [restart], for one of many runs over the same text: gives back the memory a long match took. */
        fun release() {
            top = 0
            registers.fill(-1)
            for (memo in memos) memo.release()
            if (stack.size > KEPT_STACK) stack = IntArray(INITIAL_STACK)
        }

        fun result(start: Int, end: Int): GuardedMatch {
            val caught = registers.copyOf((groupCount + 1) * 2)
            caught[0] = start
            caught[1] = end
            return GuardedMatch(input.text, caught, groupCount)
        }

        /**
         * Runs from instruction [entry] at [place] until it reaches [ACCEPT] at
         * [goal], or anywhere when [goal] is -1. Returns where it did, or -1.
         */
        fun from(entry: Int, place: Int, goal: Int): Int {
            val base = top
            val memo = memo()
            push(entry, place)
            while (top > base) {
                var at = stack[--top]
                var pc = stack[--top]
                if (pc < 0) {
                    registers[-1 - pc] = at
                    continue
                }
                while (isFresh(memo, pc, at)) {
                    when (ops[pc]) {
                        LEAF -> {
                            at = leaf(pc, at)
                            if (at < 0) break
                            pc++
                        }
                        SPLIT -> {
                            push(ys[pc], at)
                            pc = xs[pc]
                        }
                        JUMP -> pc = xs[pc]
                        SAVE -> {
                            set(xs[pc], at)
                            pc++
                        }
                        CLOSE -> {
                            // Both ends at once, so that until a group closes it holds what it caught last time.
                            set(xs[pc], registers[ys[pc]])
                            set(xs[pc] + 1, at)
                            pc++
                        }
                        LEAVE_IF_EMPTY -> if (registers[xs[pc]] == at) pc = ys[pc] else pc++
                        BACK, BACK_ANY_CASE -> {
                            at = back(pc, at)
                            if (at < 0) break
                            pc++
                        }
                        ATOMIC -> {
                            val end = inner(pc, at, -1)
                            if (end < 0) break
                            keepOnlyRegisters(innerBase)
                            at = end
                            pc = xs[pc]
                        }
                        AHEAD, AHEAD_NOT, BEHIND, BEHIND_NOT -> {
                            val found = if (ops[pc] == AHEAD || ops[pc] == AHEAD_NOT) ahead(pc, at) else behind(pc, at)
                            val negated = ops[pc] == AHEAD_NOT || ops[pc] == BEHIND_NOT
                            // A negated lookaround that fits has failed, so it must not leave its groups set.
                            if (found) if (negated) undo(innerBase) else keepOnlyRegisters(innerBase)
                            if (found == negated) break
                            pc = xs[pc]
                        }
                        ACCEPT -> {
                            if (goal < 0 || at == goal) return at
                            break
                        }
                    }
                }
            }
            return -1
        }

        private fun memo(): Memo? {
            if (!remembers) return null
            while (memos.size <= depth) {
                // A place in a memo's list of pages is half a word.
                if (!input.reserve(input.text.length / Long.SIZE_BITS / 2 + 1)) return null
                memos += Memo(input)
            }
            return memos[depth]
        }

        /**
         * Counts a step, and says whether instruction [pc] has not been tried
         * at [at] before.
         *
         * Where turns of a loop can be empty, whether this one has been so far
         * decides what happens at its end, so that is part of what was tried.
         * A loop's turn begins no later than those of the loops inside it, so
         * the ones that have not moved are always the innermost.
         */
        private fun isFresh(memo: Memo?, pc: Int, at: Int): Boolean {
            input.steps.spend(1)
            if (memo == null) return true
            var slot = pc
            var mark = marks[pc]
            while (mark != NO_MARK && registers[mark] == at) {
                slot += ops.size
                mark = outerMarks[mark]
            }
            return memo.isFresh(slot, at)
        }

        /** Where the leaf at [pc] leads from [at], as many times over as it says, or -1. */
        private fun leaf(pc: Int, from: Int): Int {
            val leaf = leaves[xs[pc]]
            var at = from
            repeat(ys[pc]) { turn ->
                if (turn > 0) input.steps.spend(1)
                val length = leaf.match(input, at)
                if (length < 0 || at + length > limit) return -1
                at += length
            }
            return at
        }

        /** Where the text its group caught leads from [at], when it comes again there, or -1. */
        private fun back(pc: Int, at: Int): Int {
            val start = registers[xs[pc] * 2]
            if (start < 0) return -1
            val length = registers[xs[pc] * 2 + 1] - start
            input.steps.spend(length / COMPARED_PER_STEP)
            val text = input.text
            if (at + length <= limit && text.startsWith(text.substring(start, start + length), at)) return at + length
            if (ops[pc] == BACK) return -1
            for (i in 0 until length) {
                if (at + i >= limit) return -1
                val caught = text[start + i]
                val here = text[at + i]
                if (!Leaf.foldsSimply(caught) || !Leaf.foldsSimply(here)) {
                    return backByEngine(text.substring(start, start + length), at)
                }
                if (caught != here && caught.lowercaseChar() != here.lowercaseChar()) return -1
            }
            return at + length
        }

        /** [back] for letters that only `java.util.regex` can compare. */
        private fun backByEngine(caught: String, at: Int): Int {
            input.steps.spend(Leaf.NATIVE_STEPS * 8 + caught.length)
            val same = Pattern.compile(Pattern.quote(caught), Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
                .matcher(input.text.substring(at, minOf(limit, at + caught.length * 3)))
            return if (same.lookingAt()) at + same.end() else -1
        }

        /** Where the stack stood when the last [inner] began. */
        private var innerBase = 0

        /**
         * Runs the instructions between [pc] and where it ends, from a clean
         * slate: what was tried there last time may have led to a match, so it
         * is no dead end.
         */
        private fun inner(pc: Int, at: Int, goal: Int): Int {
            val base = top
            depth++
            memo()?.clear()
            val found = from(pc + 1, at, goal)
            depth--
            // Set after the run, which may have set it for another inside it.
            innerBase = base
            return found
        }

        /** Whether the lookahead at [pc] fits what follows [at], to the end of the input. */
        private fun ahead(pc: Int, at: Int): Boolean {
            val outer = limit
            limit = input.text.length
            val found = inner(pc, at, -1) >= 0
            limit = outer
            return found
        }

        /** Whether the lookbehind at [pc] fits text that ends at [at], trying the nearest starts first. */
        private fun behind(pc: Int, at: Int): Boolean {
            val outer = limit
            limit = at
            var start = at
            val first = maxOf(0, at - ys[pc])
            while (start >= first && inner(pc, start, at) < 0) start--
            limit = outer
            return start >= first
        }

        /**
         * Drops every other way through what ran since [base], and keeps what
         * it takes to give the registers back if the pattern fails later on.
         */
        private fun keepOnlyRegisters(base: Int) {
            var kept = base
            var i = base
            while (i < top) {
                if (stack[i] < 0) {
                    stack[kept++] = stack[i]
                    stack[kept++] = stack[i + 1]
                }
                i += 2
            }
            top = kept
        }

        /** Puts the registers back to how they were at [base]. */
        private fun undo(base: Int) {
            while (top > base) {
                val value = stack[--top]
                val register = stack[--top]
                if (register < 0) registers[-1 - register] = value
            }
        }
    }

    /** Turns [Node]s into a program for input of at most [maxInput] characters. */
    private class Builder(
        private val groupCount: Int,
        private val groupNames: Map<String, Int>,
        private val remembers: Boolean,
        private val maxInput: Int,
    ) {

        private val ops = ArrayList<Int>()
        private val xs = ArrayList<Int>()
        private val ys = ArrayList<Int>()
        private val marks = ArrayList<Int>()
        private var mark = NO_MARK
        private val leaves = LinkedHashMap<Leaf, Int>()

        /** The groups' two ends, where each open group began, then the marks. */
        private var registers = (groupCount + 1) * 3
        private val outerMarks = HashMap<Int, Int>()

        /** Where a repeat's count is cut off: no input is long enough to tell a higher count from this one. */
        private val maxRepeat = if (maxInput == Int.MAX_VALUE) maxInput else maxInput + 1

        fun build(node: Node): GuardedPattern {
            emit(node)
            add(ACCEPT)
            leaves.keys.forEach(Leaf::prepare)
            return GuardedPattern(
                ops.toIntArray(),
                xs.toIntArray(),
                ys.toIntArray(),
                marks.toIntArray(),
                IntArray(registers) { outerMarks[it] ?: NO_MARK },
                leaves.keys.toTypedArray(),
                groupCount,
                registers,
                remembers,
                maxInput,
                ArrayList<Leaf>().takeIf { addStarts(node, it) },
                groupNames,
            )
        }

        private fun add(op: Int, x: Int = 0, y: Int = 0): Int {
            if (ops.size >= MAX_PROGRAM) throw UnreadablePattern()
            ops += op
            xs += x
            ys += y
            marks += mark
            return ops.size - 1
        }

        private fun emit(node: Node) {
            when (node) {
                is Node.Single -> addLeaf(node.leaf, 1)
                is Node.Sequence -> node.items.forEach(::emit)
                is Node.Choice -> emitChoice(node.branches)
                is Node.Group -> {
                    val opened = (groupCount + 1) * 2 + node.index
                    add(SAVE, opened)
                    emit(node.body)
                    add(CLOSE, node.index * 2, opened)
                }
                is Node.Repeat -> emitRepeat(node)
                is Node.Atomic -> emitInner(ATOMIC, node.body)
                is Node.Look -> emitInner(
                    if (node.behind) {
                        if (node.negated) BEHIND_NOT else BEHIND
                    } else {
                        if (node.negated) AHEAD_NOT else AHEAD
                    },
                    node.body,
                )
                is Node.Back -> {
                    if (node.index > groupCount) throw UnreadablePattern()
                    add(if (node.ignoreCase) BACK_ANY_CASE else BACK, node.index)
                }
            }
        }

        private fun addLeaf(leaf: Leaf, times: Int) {
            add(LEAF, leaves.getOrPut(leaf) { leaves.size }, times)
        }

        private fun emitInner(op: Int, body: Node) {
            val at = add(op, 0, maxWidth(body))
            // Nothing in here can get to the end of the turn it is part of.
            val outer = mark
            mark = NO_MARK
            emit(body)
            add(ACCEPT)
            mark = outer
            xs[at] = ops.size
        }

        private fun emitChoice(branches: List<Node>) {
            val jumps = ArrayList<Int>()
            branches.forEachIndexed { i, branch ->
                if (i == branches.lastIndex) {
                    emit(branch)
                } else {
                    val split = add(SPLIT)
                    xs[split] = ops.size
                    emit(branch)
                    jumps += add(JUMP)
                    ys[split] = ops.size
                }
            }
            for (jump in jumps) xs[jump] = ops.size
        }

        /** [body] exactly [times] over. One piece takes one instruction, whatever the count. */
        private fun emitTimes(body: Node, times: Int) {
            if (times <= 0) return
            if (body is Node.Single) {
                addLeaf(body.leaf, times)
                return
            }
            repeat(times) {
                val before = ops.size
                emit(body)
                // A body with nothing in it, such as `(?:)`, is the same however often.
                if (ops.size == before) return
            }
        }

        private fun emitRepeat(node: Node.Repeat) {
            val leaving = ArrayList<Int>()
            fun split(): Int = add(SPLIT).also { leaving += it }
            val min = minOf(node.min, maxRepeat)
            if (node.max == PatternParser.UNLIMITED) {
                emitTimes(node.body, min - 1)
                val skip = if (min == 0) split() else -1
                val loop = ops.size
                if (skip >= 0) aim(skip, loop, node.lazy)
                // A turn that takes up nothing is the last one, or it would never end.
                val outer = mark
                val turn = if (canBeEmpty(node.body)) registers++ else NO_MARK
                if (turn != NO_MARK) {
                    add(SAVE, turn)
                    outerMarks[turn] = outer
                    mark = turn
                }
                emit(node.body)
                val leave = if (turn != NO_MARK) add(LEAVE_IF_EMPTY, turn) else -1
                mark = outer
                aim(split(), loop, node.lazy)
                if (leave >= 0) ys[leave] = ops.size
            } else {
                emitTimes(node.body, min)
                repeat(minOf(node.max, maxRepeat) - min) {
                    val split = split()
                    aim(split, ops.size, node.lazy)
                    emit(node.body)
                }
            }
            for (split in leaving) if (node.lazy) xs[split] = ops.size else ys[split] = ops.size
        }

        /** Points [split] at [body], first unless [lazy]. Where it leaves to is filled in later. */
        private fun aim(split: Int, body: Int, lazy: Boolean) {
            if (lazy) ys[split] = body else xs[split] = body
        }

        /** The most characters [node] can take up, held at [maxInput]. */
        private fun maxWidth(node: Node): Int = when (node) {
            is Node.Single -> minOf(node.leaf.maxWidth, maxInput)
            is Node.Sequence -> node.items.fold(0) { sum, item -> held(sum.toLong() + maxWidth(item)) }
            is Node.Choice -> node.branches.maxOf(::maxWidth)
            is Node.Group -> maxWidth(node.body)
            is Node.Repeat -> held(minOf(node.max, maxRepeat).toLong() * maxWidth(node.body))
            is Node.Atomic -> maxWidth(node.body)
            is Node.Look -> 0
            is Node.Back -> maxInput
        }

        private fun held(width: Long): Int = minOf(width, maxInput.toLong()).toInt()
    }

    companion object {
        /** The longest input a pattern that has to fit the whole of it is run against, in characters. */
        const val MAX_INPUT = 256

        /**
         * The longest program. Only large repeat counts get anywhere near it:
         * `x{1,50}` is a hundred instructions, and 200 characters without one
         * come to a few hundred. It bounds the memory a match uses.
         */
        private const val MAX_PROGRAM = 8_000

        /**
         * Words of dead ends to keep, for the pattern and for each lookaround
         * or atomic group inside another: 8 MB. [LeafInput.reserve] holds all
         * of them together to twice that.
         */
        private const val MAX_MEMO = 1 shl 20

        /** Words of dead ends a pattern keeps between one place and the next, when there can be many patterns. */
        private const val KEPT_MEMO = 1 shl 12

        /** Numbers the stack holds between one place and the next, likewise. */
        private const val KEPT_STACK = 1 shl 10

        /** Numbers the stack may hold, 16 MB. ICU has a limit of its own for the same reason. */
        private const val MAX_STACK = 1 shl 22

        /** Register 0 is where the whole match starts, so no loop ever uses it. */
        private const val NO_MARK = 0

        private const val INITIAL_STACK = 64

        /** Words of memory cleared for the price of one step. */
        private const val CLEARED_PER_STEP = 16

        /** Characters of a backreference compared for the price of one step. */
        private const val COMPARED_PER_STEP = 8

        private const val LEAF = 0
        private const val SPLIT = 1
        private const val JUMP = 2
        private const val SAVE = 3
        private const val CLOSE = 4
        private const val LEAVE_IF_EMPTY = 5
        private const val BACK = 6
        private const val BACK_ANY_CASE = 7
        private const val ATOMIC = 8
        private const val AHEAD = 9
        private const val AHEAD_NOT = 10
        private const val BEHIND = 11
        private const val BEHIND_NOT = 12
        private const val ACCEPT = 13

        /**
         * [node], which [parser] read, ready to run on input of at most
         * [maxInput] characters.
         */
        internal fun of(node: Node, parser: PatternParser, maxInput: Int): GuardedPattern =
            Builder(parser.groupCount, parser.names, remembers = !parser.hasBackreference, maxInput).build(node)

        /**
         * Adds to [leaves] every one that can take up the first character
         * [node] does. False when a backreference might, as it can start with
         * anything.
         */
        private fun addStarts(node: Node, leaves: MutableList<Leaf>): Boolean = when (node) {
            is Node.Single -> {
                if (!node.leaf.zeroWidth) leaves += node.leaf
                true
            }
            is Node.Sequence -> {
                // The first piece that has to take something up is the last that can be first.
                val last = node.items.indexOfFirst { !canBeEmpty(it) }
                (if (last < 0) node.items else node.items.subList(0, last + 1)).all { addStarts(it, leaves) }
            }
            is Node.Choice -> node.branches.all { addStarts(it, leaves) }
            is Node.Group -> addStarts(node.body, leaves)
            is Node.Repeat -> addStarts(node.body, leaves)
            is Node.Atomic -> addStarts(node.body, leaves)
            is Node.Look -> true
            is Node.Back -> false
        }

        /** Whether [node] can fit without taking up a character. */
        private fun canBeEmpty(node: Node): Boolean = when (node) {
            is Node.Single -> node.leaf.zeroWidth
            is Node.Sequence -> node.items.all(::canBeEmpty)
            is Node.Choice -> node.branches.any(::canBeEmpty)
            is Node.Group -> canBeEmpty(node.body)
            is Node.Repeat -> node.min == 0 || canBeEmpty(node.body)
            is Node.Atomic -> canBeEmpty(node.body)
            is Node.Look -> true
            is Node.Back -> true
        }
    }
}
