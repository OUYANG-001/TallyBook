package com.example.tallybook.presentation.main.mine

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.tallybook.utils.IconConstants

data class FeatureItem(val icon: String, val title: String)

data class SettingItem(val icon: String, val title: String)

class MineViewModel : ViewModel() {

    private val _featureList = MutableLiveData<List<FeatureItem>>()
    val featureList: LiveData<List<FeatureItem>> = _featureList

    private val _settingList = MutableLiveData<List<SettingItem>>()
    val settingList: LiveData<List<SettingItem>> = _settingList

    private val _navigationEvent = MutableLiveData<String?>()
    val navigationEvent: LiveData<String?> = _navigationEvent

    init {
        _featureList.value = listOf(
            FeatureItem(IconConstants.ZIDONGJIZHANG, "账单管理"),
            FeatureItem(IconConstants.FENLEIGUANLI, "分类管理"),
            FeatureItem(IconConstants.DINGSHI, "智能记账"),
            FeatureItem(IconConstants.YUSUANGUANLI, "预算管理")
        )
        _settingList.value = listOf(
            SettingItem(IconConstants.GERENXINXI, "个人信息"),
            SettingItem(IconConstants.WENTIFANKUI, "问题反馈"),
            SettingItem(IconConstants.YONGHUXIEYI, "用户协议"),
            SettingItem(IconConstants.YINSIXIEYI, "隐私协议"),
            SettingItem(IconConstants.GENGDUO_SHEZHI, "更多设置")
        )
    }

    fun onFeatureClicked(title: String) {
        _navigationEvent.value = "feature_$title"
    }

    fun onSettingClicked(title: String) {
        _navigationEvent.value = "setting_$title"
    }

    fun onProfileClicked() {
        _navigationEvent.value = "profile_header"
    }

    fun onNavigationHandled() {
        _navigationEvent.value = null
    }
}
