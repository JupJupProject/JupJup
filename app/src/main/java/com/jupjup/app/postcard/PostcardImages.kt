package com.jupjup.app.postcard

import androidx.annotation.DrawableRes
import com.jupjup.app.Places
import com.jupjup.app.R

object PostcardImages{
    @DrawableRes
    fun forPlace(placeId: String): Int? = when (placeId){
        "mjc" -> R.drawable.postcard_mjc
        "hongje_falls" -> R.drawable.postcard_hongje_falls
        "baengnyeon_market" -> R.drawable.postcard_baengnyeon_market
        "saerom_library" -> R.drawable.postcard_saerom_library
        "seodaemun_sports_center" -> R.drawable.postcard_seodaemun_sports_center
        "baengnyeonsa" -> R.drawable.postcard_baengnyeonsa
        "natural_history_museum" -> R.drawable.postcard_natural_history_museum
        "gungdong_park" -> R.drawable.postcard_gungdong_park
        "pobangteo_market" -> R.drawable.postcard_pobangteo_market
        "mju_campus" -> R.drawable.postcard_mju_campus
        else -> groupPlaceArt(placeId)
    }

    /** 그룹 장소는 사진 대신 등록할 때 고른 그림(꽃·고양이·강아지). 아직 불러오지 않은 장소면 null */
    @DrawableRes
    private fun groupPlaceArt(placeId: String): Int? {
        val place = Places.find(placeId)?.takeIf { it.groupId != null } ?: return null
        return PostcardArt.of(place.artId, place.id).drawable
    }
}