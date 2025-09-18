package ench.autodropx.forge.feature.drop

object DropAlgorithm {
    data class State(
        val slotItems: Int,
        val handItems: Int,
        val dropped: Int,
    ) {
        override fun toString(): String = "SLOT: $slotItems, HAND: $handItems, DROPPED: $dropped"
    }

    data class Operation(
        val action: DropManager.Action,
        val name: String,
        val description: String,
    )

    data class Solution(
        val operations: List<Operation>,
        val steps: Int,
    ) {
        fun printSolution() {
            println("最小操作次数: $steps")
            println("操作序列:")
            operations.forEachIndexed { index, op ->
                println("${index + 1}. ${op.name}: ${op.description}")
            }
        }
    }

    /**
     * 新增 minKeep 参数
     */
    fun solve(
        total: Int,
        drop: Int,
        minKeep: Int,
    ): Solution? {
        if (drop >= total || drop <= 0) {
            return null
        }

        val queue = mutableListOf<Pair<State, List<Operation>>>()
        val visited = mutableSetOf<State>()

        val initialState = State(total, 0, 0)
        queue.add(Pair(initialState, emptyList()))
        visited.add(initialState)

        while (queue.isNotEmpty()) {
            val (currentState, operations) = queue.removeFirst()

            // 检查是否达到目标状态
            if (currentState.dropped == drop &&
                currentState.handItems == 0 &&
                currentState.slotItems == total - drop
            ) {
                return Solution(operations, operations.size)
            }

            val nextStates = generateNextStates(currentState, total, drop, minKeep)

            for ((nextState, operation) in nextStates) {
                if (nextState !in visited && isValidState(nextState, total, drop, minKeep)) {
                    visited.add(nextState)
                    queue.add(Pair(nextState, operations + operation))
                }
            }
        }

        return null
    }

    private fun generateNextStates(
        state: State,
        total: Int,
        drop: Int,
        minKeep: Int,
    ): List<Pair<State, Operation>> {
        val nextStates = mutableListOf<Pair<State, Operation>>()

        // 操作1: 空手右键SLOT选取一多半物品（需要空手且SLOT有物品）
        if (state.handItems == 0 && state.slotItems > minKeep) {
            val takeItems = (state.slotItems - minKeep + 1) / 2 // 保留 minKeep
            val newState =
                State(
                    slotItems = state.slotItems - takeItems,
                    handItems = takeItems,
                    dropped = state.dropped,
                )
            nextStates.add(
                Pair(
                    newState,
                    Operation(
                        DropManager.Action.TAKE_HALF,
                        "空手右键SLOT",
                        "从SLOT取出${takeItems}个物品到手上",
                    ),
                ),
            )
        }

        // 操作2: 手上有东西右键SLOT放一个进去（需要手上有物品）
        if (state.handItems > 0) {
            val newState =
                State(
                    slotItems = state.slotItems + 1,
                    handItems = state.handItems - 1,
                    dropped = state.dropped,
                )
            nextStates.add(
                Pair(
                    newState,
                    Operation(
                        DropManager.Action.PLACE_INTO_SLOT,
                        "手持右键SLOT",
                        "将手上1个物品放入SLOT",
                    ),
                ),
            )
        }

        // 操作3: 手上有东西左键外面扔出全部（需要手上有物品）
        if (state.handItems > 0) {
            val newState =
                State(
                    slotItems = state.slotItems,
                    handItems = 0,
                    dropped = state.dropped + state.handItems,
                )
            nextStates.add(
                Pair(
                    newState,
                    Operation(
                        DropManager.Action.DROP_HAND,
                        "手持左键外面",
                        "扔出手上所有${state.handItems}个物品",
                    ),
                ),
            )
        }

        // 操作4: 空手对SLOT按Q扔出一个（需要空手且SLOT有物品且槽数 > minKeep）
        if (state.handItems == 0 && state.slotItems > minKeep) {
            val newState =
                State(
                    slotItems = state.slotItems - 1,
                    handItems = 0,
                    dropped = state.dropped + 1,
                )
            nextStates.add(
                Pair(
                    newState,
                    Operation(
                        DropManager.Action.DROP_SLOT,
                        "空手按Q",
                        "从SLOT扔出1个物品",
                    ),
                ),
            )
        }

        return nextStates
    }

    private fun isValidState(
        state: State,
        total: Int,
        drop: Int,
        minKeep: Int,
    ): Boolean =
        state.slotItems >= minKeep &&
            state.handItems >= 0 &&
            state.dropped <= drop
}
