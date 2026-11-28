package com.jupjup.app

import com.jupjup.app.postcard.GroupMember
import com.jupjup.app.postcard.PostcardGroup
import com.jupjup.app.postcard.PostcardSendRule
import com.jupjup.app.postcard.SendBlockReason
import com.jupjup.app.postcard.TargetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 엽서 전송 규칙 (기획서 3-1, 3-2) 검증 */
class PostcardSendRuleTest {

    private val me = GroupMember("me", "나")
    private val a = GroupMember("a", "A")
    private val b = GroupMember("b", "B")
    private val c = GroupMember("c", "C")
    private val fullGroup = PostcardGroup("g", "4명 그룹", listOf(me, a, b, c))
    private val soloGroup = PostcardGroup("s", "나만", listOf(me))

    @Test
    fun 그룹전체_전송은_본인을_제외한_구성원() {
        val receivers = PostcardSendRule.receivers(fullGroup, me.uid, TargetType.GROUP, null)
        assertEquals(listOf(a, b, c), receivers)
    }

    @Test
    fun 개인_전송은_선택한_1명() {
        val receivers = PostcardSendRule.receivers(fullGroup, me.uid, TargetType.INDIVIDUAL, b.uid)
        assertEquals(listOf(b), receivers)
    }

    @Test
    fun 개인_전송에서_본인을_고르면_수신자_없음() {
        val receivers = PostcardSendRule.receivers(fullGroup, me.uid, TargetType.INDIVIDUAL, me.uid)
        assertEquals(emptyList<GroupMember>(), receivers)
    }

    @Test
    fun 부족_수량_계산() {
        assertEquals(1, PostcardSendRule.shortage(ownedCount = 2, requiredCount = 3))
        assertEquals(0, PostcardSendRule.shortage(ownedCount = 3, requiredCount = 3))
        assertEquals(0, PostcardSendRule.shortage(ownedCount = 5, requiredCount = 1))
    }

    @Test
    fun 보유_수량이_수신자_수_이상이면_전송_가능() {
        assertNull(PostcardSendRule.blockReason(3, listOf(a, b, c), "안녕"))
    }

    @Test
    fun 보유_수량이_부족하면_전송_불가() {
        assertEquals(SendBlockReason.SHORTAGE, PostcardSendRule.blockReason(2, listOf(a, b, c), "안녕"))
        assertEquals(SendBlockReason.SHORTAGE, PostcardSendRule.blockReason(0, listOf(a), ""))
    }

    @Test
    fun 받을_사람이_없으면_전송_불가() {
        val receivers = PostcardSendRule.receivers(soloGroup, me.uid, TargetType.GROUP, null)
        assertEquals(SendBlockReason.NO_RECEIVER, PostcardSendRule.blockReason(5, receivers, "안녕"))
    }

    @Test
    fun 메시지는_50자까지_허용() {
        assertNull(PostcardSendRule.blockReason(1, listOf(a), "가".repeat(50)))
        assertEquals(
            SendBlockReason.MESSAGE_TOO_LONG,
            PostcardSendRule.blockReason(1, listOf(a), "가".repeat(51)),
        )
    }

    @Test
    fun 빈_메시지도_전송_가능() {
        assertNull(PostcardSendRule.blockReason(1, listOf(a), ""))
    }
}
