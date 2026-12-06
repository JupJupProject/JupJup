package com.jupjup.app.postcard

import androidx.annotation.DrawableRes
import com.jupjup.app.R

/**
 * 그룹 장소 엽서 그림. 그룹 장소는 실제 사진이 없어서 등록할 때 셋 중 하나를 고른다.
 * id는 Firestore `groups/{inviteCode}/places/{placeId}`의 `art` 값 (firestore.rules에서 같은 목록으로 검사).
 */
enum class PostcardArt(val id: String, val label: String, @DrawableRes val drawable: Int) {
    FLOWER("flower", "꽃", R.drawable.postcard_art_flower),
    CAT("cat", "고양이", R.drawable.postcard_art_cat),
    DOG("dog", "강아지", R.drawable.postcard_art_dog);

    companion object {
        val DEFAULT = FLOWER

        /**
         * 저장된 art 값 → 그림. `art` 필드가 생기기 전에 등록된 장소는 값이 없으므로
         * 장소 id로 셋 중 하나를 고정해서 고른다(같은 장소는 어느 화면·기기에서나 같은 그림).
         */
        fun of(artId: String?, placeId: String): PostcardArt =
            entries.firstOrNull { it.id == artId }
                ?: entries[Math.floorMod(placeId.hashCode(), entries.size)]
    }
}
