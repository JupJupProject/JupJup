package com.jupjup.app

import com.naver.maps.geometry.LatLng

/** 지도 마커와 엽서 상세 화면에서 공통으로 사용할 장소 정보 */
data class PostcardPlace(
    val id: String,
    val name: String,
    val position: LatLng,
    val category: String,
    val designId: String? = null,
    val groupId: String? = null,
    /** 그룹 장소 엽서 그림 id (PostcardArt). 사진이 있는 기본 10곳은 null */
    val artId: String? = null
)

/** 엽서를 주울 수 있는 장소 10곳. 지도(MainActivity)와 엽서 디자인(필드 노트 좌표 등)이 같이 쓴다. */
object Places {
    val all = listOf(
        PostcardPlace("mjc", "명지전문대학", LatLng(37.584650, 126.925401), "학교"),
        PostcardPlace("hongje_falls", "홍제폭포", LatLng(37.580479, 126.937320), "관광 명소"),
        PostcardPlace("baengnyeon_market", "백련시장", LatLng(37.577105, 126.923121), "전통시장"),
        PostcardPlace("saerom_library", "남가좌새롬어린이도서관", LatLng(37.578350, 126.923994), "도서관"),
        PostcardPlace("seodaemun_sports_center", "서대문문화체육회관", LatLng(37.580782, 126.931576), "체육시설"),
        PostcardPlace("baengnyeonsa", "백련사", LatLng(37.586422, 126.927207), "사찰"),
        PostcardPlace("natural_history_museum", "서대문자연사박물관", LatLng(37.576566, 126.937613), "박물관"),
        PostcardPlace("gungdong_park", "궁동근린공원", LatLng(37.570864, 126.924924), "공원"),
        PostcardPlace("pobangteo_market", "포방터시장", LatLng(37.598775, 126.949739), "전통시장"),
        PostcardPlace("mju_campus", "명지대학교 인문캠퍼스", LatLng(37.580597, 126.923025), "학교"),
    )

    private val groupPlaces = mutableMapOf<String, PostcardPlace>()
    fun putGroupPlace(place: PostcardPlace){
        groupPlaces[place.id] = place
    }
    fun clearGroupPlace(){
        groupPlaces.clear()
    }
    fun find(id: String): PostcardPlace? = all.firstOrNull { it.id == id } ?: groupPlaces[id]
}
