package com.jupjup.app

import androidx.annotation.ColorRes

/**
 * 그룹마다 고정된 색. 그룹 목록 아바타와 지도 그룹 장소 핀 테두리가 같이 쓴다.
 * 그룹 ID(초대 코드)로 정하니까 목록 순서가 바뀌어도, 어느 화면·어느 멤버 폰에서도 같은 그룹은 같은 색이다.
 * DB에 저장하지 않는 대신 그룹이 많으면 서로 다른 그룹이 같은 색일 수 있다(8색).
 */
object GroupColors {

    data class Tone(
        /** 핀 테두리, 아바타 글자 */
        @ColorRes val strong: Int,
        /** 아바타 바탕 */
        @ColorRes val container: Int,
    )

    private val TONES = listOf(
        Tone(R.color.group_teal, R.color.group_teal_container),
        Tone(R.color.group_blue, R.color.group_blue_container),
        Tone(R.color.group_amber, R.color.group_amber_container),
        Tone(R.color.group_violet, R.color.group_violet_container),
        Tone(R.color.group_rose, R.color.group_rose_container),
        Tone(R.color.group_olive, R.color.group_olive_container),
        Tone(R.color.group_cyan, R.color.group_cyan_container),
        Tone(R.color.group_plum, R.color.group_plum_container),
    )

    fun of(groupId: String): Tone = TONES[Math.floorMod(groupId.hashCode(), TONES.size)]
}
