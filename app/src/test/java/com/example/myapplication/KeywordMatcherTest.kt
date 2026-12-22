package com.example.myapplication

import com.example.myapplication.sms.matchKeywords
import org.junit.Assert.assertEquals
import org.junit.Test

class KeywordMatcherTest {
    private val defaults = listOf(
        "未按规定停放",
        "立即驶离",
        "违停",
        "挪车",
        "违法停车",
        "违反规定停放",
    )

    private val fuzhouPoliceParkingSms =
        "【福州交警】您的小型汽车闽A620FZ于2026年12月21日10时56分在闽侯县新港大道未按规定停放已被记录，" +
            "请立即驶离，未及时驶离的，将依法予以处罚，谢谢配合!"

    private val fuzhouPoliceOtpSms =
        "【福州交警】验证码：485173。尊敬的用户，您正在办理(用户登录)，我们不会向您索要此验证码，切勿告知他人！"

    @Test
    fun matchesFuzhouTrafficPoliceParkingSms() {
        assertEquals(
            listOf("未按规定停放", "立即驶离"),
            matchKeywords(fuzhouPoliceParkingSms, defaults),
        )
    }

    @Test
    fun matchesHistoricalViolationNotice() {
        val body = "【福州交警】您的小型汽车闽A620FZ于2026年9月24日14时56分在福州市闽侯县新港大道554米，" +
            "被交通技术监控设备记录了『汽车类机动车在道路上违反规定停放的』的违法行为。"
        assertEquals(listOf("违反规定停放"), matchKeywords(body, defaults))
    }

    @Test
    fun doesNotTriggerOnFuzhouTrafficPoliceOtpSms() {
        assertEquals(emptyList<String>(), matchKeywords(fuzhouPoliceOtpSms, defaults))
    }

    @Test
    fun ignoresCaseTrimsKeywordsAndDeduplicates() {
        assertEquals(
            listOf("move", "CAR"),
            matchKeywords("Please MOVE your CAR now", listOf(" move ", "CAR", " ", "car")),
        )
    }

    @Test
    fun returnsEmptyForBlankBodyOrNoMatch() {
        assertEquals(emptyList<String>(), matchKeywords("   ", defaults))
        assertEquals(emptyList<String>(), matchKeywords("今天天气不错", defaults))
        assertEquals(emptyList<String>(), matchKeywords(fuzhouPoliceParkingSms, emptyList()))
    }
}
