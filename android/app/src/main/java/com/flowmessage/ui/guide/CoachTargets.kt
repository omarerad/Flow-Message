package com.flowmessage.ui.guide

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

internal enum class GuideTarget { TAB, CONVERSATION, QUICK_MESSAGE_OPTIONS, TRANSLATE, TRANSLATE_ATTACHMENT, SEND, MESSAGE, MESSAGE_ACTION }

internal class CoachTargets {
    private val positions = mutableStateMapOf<TargetNode, TargetPosition>()

    fun target(role: Any, rank: Int = 0): Modifier = TargetElement(this, role, rank)

    fun bounds(role: Any, viewport: Rect): Rect? = positions.values.asSequence()
        .filter { it.role == role && viewport.contains(it.bounds.center) }
        .map { it.copy(bounds = it.bounds.intersect(viewport)) }
        .filter { it.bounds.width > 1f && it.bounds.height > 1f }
        .minByOrNull { it.rank }?.bounds

    private data class TargetPosition(val role: Any, val rank: Int, val bounds: Rect)

    private data class TargetElement(val owner: CoachTargets, val role: Any, val rank: Int) :
        ModifierNodeElement<TargetNode>() {
        override fun create() = TargetNode(owner, role, rank)
        override fun update(node: TargetNode) = node.update(owner, role, rank)
        override fun InspectorInfo.inspectableProperties() { name = "coachTarget" }
    }

    private class TargetNode(
        private var owner: CoachTargets,
        private var role: Any,
        private var rank: Int
    ) : Modifier.Node(), GlobalPositionAwareModifierNode {
        private var coordinates: LayoutCoordinates? = null

        override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
            this.coordinates = coordinates
            val bounds = coordinates.boundsInWindow()
            if (bounds.width > 1f && bounds.height > 1f) {
                owner.positions[this] = TargetPosition(role, rank, bounds)
            } else {
                owner.positions.remove(this)
            }
        }

        fun update(owner: CoachTargets, role: Any, rank: Int) {
            this.owner.positions.remove(this)
            this.owner = owner
            this.role = role
            this.rank = rank
            coordinates?.takeIf { it.isAttached }?.let(::onGloballyPositioned)
        }

        override fun onDetach() {
            owner.positions.remove(this)
            coordinates = null
        }
    }
}
