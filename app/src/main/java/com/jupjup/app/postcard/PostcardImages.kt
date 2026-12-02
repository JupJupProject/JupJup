package com.jupjup.app.postcard

import androidx.annotation.DrawableRes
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
        else -> null
    }
}