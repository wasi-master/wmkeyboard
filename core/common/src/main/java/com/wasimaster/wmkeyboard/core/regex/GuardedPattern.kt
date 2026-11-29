package com.wasimaster.wmkeyboard.core.regex

/**
 * The steps a match may still take. One budget can be shared by several
 * matches, to bound all of them together.
 */
class StepBudget(steps: Int) {

    /** Steps not yet taken; below zero once a match has run out. */
    var left: Int = steps
        private set

    /** Takes [count] steps, or throws [GuardedRegex.Runaway] when there are not that many left. */
    fun spend(count: Int) {
        left -= count
        if (left < 0) throw GuardedRegex.Runaway()
    }
}

/** What a [GuardedPattern] caught. */
class GuardedMatch internal constructor(private val input: String, private val registers: IntArray, val groupCount: Int) {

    /** The text of group [index], 0 for the whole match, or null when the group took no part. */
    fun group(index: Int): String? {
        val start = registers[index * 2]
        val end = registers[index * 2 + 1]
        return if (start < 0 || end < start) null else input.substring(start, end)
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
 * So the choices are made here: repeats, alternatives, groups and lookarounds
 * become a small program, run by backtracking in the order `java.util.regex`
 * uses, so the same match wins and catches the same groups. Two things bound
 * it:
 *
 *  - **It never tries a dead end twice.** Coming back to the same instruction
 *    at the same place in the input can only fail the way it did the first
 *    time, since no pattern here can ask what a group caught (see
 *    [GuardedRegex.Fault.BACKREFERENCE]). That holds a match to the size of
 *    the pattern times the length of the input, however many ways there are
 *    through it. What is inside an atomic group or a lookaround starts afresh
 *    each time it is reached, so those can cost more.
 *  - **Every step is counted**, questions to `java.util.regex` about single
 *    pieces ([Leaf]) included, and a match that runs out of its [StepBudget]
 *    throws [GuardedRegex.Runaway].
 *
 * Safe to use from several threads at once.
 */
class GuardedPattern internal constructor(
    private val ops: IntArray,
    private val xs: IntArray,
    private val ys: IntArray,
    /** For each instruction inside a loop whose turns can be empty, the register that says where the turn began. */
    private val marks: IntArray,
    private val leaves: Array<Leaf>,
    private val groupCount: Int,
    private val registerCount: Int,
) {

    private val hasMarks = marks.any { it != NO_MARK }

    /**
     * Matches the whole of [input], or returns null when it does not fit.
     * Input longer than [MAX_INPUT] never fits.
     *
     * @throws GuardedRegex.Runaway when it takes more steps than [steps] has left.
     */
    fun match(input: String, steps: StepBudget): GuardedMatch? {
        if (input.length > MAX_INPUT) return null
        val run = Run(LeafInput(input, steps))
        if (run.from(0, 0, input.length) < 0) return null
        run.registers[0] = 0
        run.registers[1] = input.length
        return GuardedMatch(input, run.registers, groupCount)
    }

    private inner class Run(private val input: LeafInput) {

        val registers = IntArray(registerCount) { -1 }

        /**
         * One bit for each instruction at each place in the input, set once it
         * has been tried. Where a turn of a loop can be empty, whether it has
         * been so far decides what happens at its end, so the second half of
         * the array is for instructions reached before it took anything up.
         */
        private val rowSize = input.text.length / Long.SIZE_BITS + 1
        private val half = ops.size * rowSize
        private val tried = LongArray(if (hasMarks) half * 2 else half)

        /** Where the input ends for now. A lookbehind sees no further than where it stands. */
        private var limit = input.text.length

        /**
         * Pairs, newest last: an instruction and the place to try it at, or a
         * register (as -1 - its number) and the value to give back to it.
         */
        private var stack = IntArray(INITIAL_STACK)
        private var top = 0

        private fun push(a: Int, b: Int) {
            if (top + 2 > stack.size) stack = stack.copyOf(stack.size * 2)
            stack[top++] = a
            stack[top++] = b
        }

        private fun set(register: Int, value: Int) {
            push(-1 - register, registers[register])
            registers[register] = value
        }

        /**
         * Runs from instruction [entry] at [place] until it reaches [ACCEPT] at
         * [goal], or anywhere when [goal] is -1. Returns where it did, or -1.
         */
        fun from(entry: Int, place: Int, goal: Int): Int {
            val base = top
            push(entry, place)
            while (top > base) {
                var at = stack[--top]
                var pc = stack[--top]
                if (pc < 0) {
                    registers[-1 - pc] = at
                    continue
                }
                while (isFresh(pc, at)) {
                    when (ops[pc]) {
                        LEAF -> {
                            val length = leaves[xs[pc]].match(input, at)
                            if (length < 0 || at + length > limit) break
                            at += length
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
                        LEAVE_IF_EMPTY -> if (registers[xs[pc]] == at) pc = ys[pc] else pc++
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

        /** Counts a step, and says whether instruction [pc] has not been tried at [at] before. */
        private fun isFresh(pc: Int, at: Int): Boolean {
            input.steps.spend(1)
            val mark = marks[pc]
            val unmoved = mark != NO_MARK && registers[mark] == at
            val index = pc * rowSize + (at shr 6) + if (unmoved) half else 0
            val bit = 1L shl at
            if (tried[index] and bit != 0L) return false
            tried[index] = tried[index] or bit
            return true
        }

        /** Where the stack stood when the last [inner] or [behind] began. */
        private var innerBase = 0

        /**
         * Runs the instructions between [pc] and where it ends, from a clean
         * slate: what was tried there last time may have led to a match, so it
         * is no dead end. Clearing is work too, so it counts.
         */
        private fun inner(pc: Int, at: Int, goal: Int): Int {
            val begin = (pc + 1) * rowSize
            val end = xs[pc] * rowSize
            input.steps.spend((end - begin) / CLEARED_PER_STEP)
            tried.fill(0L, begin, end)
            if (hasMarks) tried.fill(0L, half + begin, half + end)
            val base = top
            val found = from(pc + 1, at, goal)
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

    /** Turns [Node]s into a program. */
    private class Builder(private val groupCount: Int) {

        private val ops = ArrayList<Int>()
        private val xs = ArrayList<Int>()
        private val ys = ArrayList<Int>()
        private val marks = ArrayList<Int>()
        private var mark = NO_MARK
        private val leaves = LinkedHashMap<Leaf, Int>()
        private var registers = (groupCount + 1) * 2

        fun build(node: Node): GuardedPattern {
            emit(node)
            add(ACCEPT)
            leaves.keys.forEach(Leaf::prepare)
            return GuardedPattern(
                ops.toIntArray(),
                xs.toIntArray(),
                ys.toIntArray(),
                marks.toIntArray(),
                leaves.keys.toTypedArray(),
                groupCount,
                registers,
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
                is Node.Single -> add(LEAF, leaves.getOrPut(node.leaf) { leaves.size })
                is Node.Sequence -> node.items.forEach(::emit)
                is Node.Choice -> emitChoice(node.branches)
                is Node.Group -> {
                    add(SAVE, node.index * 2)
                    emit(node.body)
                    add(SAVE, node.index * 2 + 1)
                }
                is Node.Repeat -> emitRepeat(node)
                is Node.Atomic -> emitInner(ATOMIC, node.body, 0)
                is Node.Look -> {
                    val op = if (node.behind) {
                        if (node.negated) BEHIND_NOT else BEHIND
                    } else {
                        if (node.negated) AHEAD_NOT else AHEAD
                    }
                    emitInner(op, node.body, maxWidth(node.body))
                }
            }
        }

        private fun emitInner(op: Int, body: Node, width: Int) {
            val at = add(op, 0, width)
            emit(body)
            add(ACCEPT)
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

        private fun emitRepeat(node: Node.Repeat) {
            val leaving = ArrayList<Int>()
            fun split(): Int = add(SPLIT).also { leaving += it }
            if (node.max == PatternParser.UNLIMITED) {
                repeat(minOf(node.min, MAX_REPEAT) - 1) { emit(node.body) }
                val skip = if (node.min == 0) split() else -1
                val loop = ops.size
                if (skip >= 0) aim(skip, loop, node.lazy)
                // A turn that takes up nothing is the last one, or it would never end.
                val outer = mark
                val turn = if (canBeEmpty(node.body)) registers++ else NO_MARK
                if (turn != NO_MARK) {
                    add(SAVE, turn)
                    mark = turn
                }
                emit(node.body)
                val leave = if (turn != NO_MARK) add(LEAVE_IF_EMPTY, turn) else -1
                mark = outer
                aim(split(), loop, node.lazy)
                if (leave >= 0) ys[leave] = ops.size
            } else {
                val min = minOf(node.min, MAX_REPEAT)
                val max = minOf(node.max, MAX_REPEAT)
                repeat(min) { emit(node.body) }
                repeat(max - min) {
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
    }

    companion object {
        /** The longest input a pattern is run against, in characters. */
        const val MAX_INPUT = 256

        /**
         * Where a repeat's count is cut off. No input is long enough to tell a
         * higher count from this one.
         */
        internal const val MAX_REPEAT = MAX_INPUT + 1

        /**
         * The longest program. Only large repeat counts get anywhere near it,
         * because `x{50}` is fifty instructions: 200 characters without one
         * come to a few hundred. It bounds the memory a match uses.
         */
        private const val MAX_PROGRAM = 8_000

        /** Register 0 is where the whole match starts, so no loop ever uses it. */
        private const val NO_MARK = 0

        private const val INITIAL_STACK = 64

        /** Words of memory cleared for the price of one step. */
        private const val CLEARED_PER_STEP = 16

        private const val LEAF = 0
        private const val SPLIT = 1
        private const val JUMP = 2
        private const val SAVE = 3
        private const val LEAVE_IF_EMPTY = 4
        private const val ATOMIC = 5
        private const val AHEAD = 6
        private const val AHEAD_NOT = 7
        private const val BEHIND = 8
        private const val BEHIND_NOT = 9
        private const val ACCEPT = 10

        internal fun of(node: Node, groupCount: Int): GuardedPattern = Builder(groupCount).build(node)

        /** Whether [node] can fit without taking up a character. */
        private fun canBeEmpty(node: Node): Boolean = when (node) {
            is Node.Single -> node.leaf.zeroWidth
            is Node.Sequence -> node.items.all(::canBeEmpty)
            is Node.Choice -> node.branches.any(::canBeEmpty)
            is Node.Group -> canBeEmpty(node.body)
            is Node.Repeat -> node.min == 0 || canBeEmpty(node.body)
            is Node.Atomic -> canBeEmpty(node.body)
            is Node.Look -> true
        }

        /** The most characters [node] can take up, held at [MAX_INPUT]. */
        private fun maxWidth(node: Node): Int = when (node) {
            is Node.Single -> minOf(node.leaf.maxWidth, MAX_INPUT)
            is Node.Sequence -> node.items.fold(0) { sum, item -> minOf(sum + maxWidth(item), MAX_INPUT) }
            is Node.Choice -> node.branches.maxOf(::maxWidth)
            is Node.Group -> maxWidth(node.body)
            is Node.Repeat -> minOf(minOf(node.max, MAX_REPEAT) * maxWidth(node.body), MAX_INPUT)
            is Node.Atomic -> maxWidth(node.body)
            is Node.Look -> 0
        }
    }
}
