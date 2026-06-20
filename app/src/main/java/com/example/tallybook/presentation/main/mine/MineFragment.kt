package com.example.tallybook.presentation.main.mine

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.tallybook.databinding.FragmentMineBinding
import com.example.tallybook.presentation.feature.autobook.SmartBookActivity
import com.example.tallybook.presentation.feature.billmanage.BillManageActivity
import com.example.tallybook.presentation.feature.budget.BudgetManageActivity
import com.example.tallybook.presentation.feature.category.CategoryManageActivity
import com.example.tallybook.presentation.feature.feedback.FeedbackActivity
import com.example.tallybook.presentation.feature.legal.PrivacyPolicyActivity
import com.example.tallybook.presentation.feature.legal.UserAgreementActivity
import com.example.tallybook.presentation.feature.profile.ProfileActivity
import com.example.tallybook.presentation.feature.settings.SettingsActivity
import com.example.tallybook.utils.UserProfilePrefs

class MineFragment : Fragment() {

    private var binding: FragmentMineBinding? = null
    private val viewModel: MineViewModel by viewModels()

    private val featureAdapter = FeatureAdapter { viewModel.onFeatureClicked(it) }
    private val settingAdapter = SettingAdapter { viewModel.onSettingClicked(it) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentMineBinding.inflate(inflater, container, false)
        binding!!.recyclerFeatures.layoutManager = GridLayoutManager(requireContext(), 4)
        binding!!.recyclerFeatures.adapter = featureAdapter
        binding!!.recyclerSetting.layoutManager = LinearLayoutManager(requireContext())
        binding!!.recyclerSetting.adapter = settingAdapter

        binding!!.headerLayout.setOnClickListener { viewModel.onProfileClicked() }
        binding!!.avatar.setOnClickListener { viewModel.onProfileClicked() }
        binding!!.userName.setOnClickListener { viewModel.onProfileClicked() }

        observeViewModel()
        refreshProfile()
        return binding!!.root
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
    }

    private fun refreshProfile() {
        val ctx = requireContext()
        binding?.userName?.text = UserProfilePrefs.getNickname(ctx)
        binding?.avatar?.let { UserProfilePrefs.applyAvatar(it, ctx) }
    }

    private fun observeViewModel() {
        viewModel.featureList.observe(viewLifecycleOwner) { featureAdapter.submit(it) }
        viewModel.settingList.observe(viewLifecycleOwner) { settingAdapter.submit(it) }
        viewModel.navigationEvent.observe(viewLifecycleOwner) { destination ->
            if (destination == null) return@observe
            when (destination) {
                "profile_header", "setting_个人信息" ->
                    startActivity(Intent(requireContext(), ProfileActivity::class.java))
                "feature_账单管理" ->
                    startActivity(Intent(requireContext(), BillManageActivity::class.java))
                "feature_分类管理" ->
                    startActivity(Intent(requireContext(), CategoryManageActivity::class.java))
                "feature_智能记账" ->
                    startActivity(Intent(requireContext(), SmartBookActivity::class.java))
                "feature_预算管理" ->
                    startActivity(Intent(requireContext(), BudgetManageActivity::class.java))
                "setting_问题反馈" ->
                    startActivity(Intent(requireContext(), FeedbackActivity::class.java))
                "setting_用户协议" ->
                    startActivity(Intent(requireContext(), UserAgreementActivity::class.java))
                "setting_隐私协议" ->
                    startActivity(Intent(requireContext(), PrivacyPolicyActivity::class.java))
                "setting_更多设置" ->
                    startActivity(Intent(requireContext(), SettingsActivity::class.java))
            }
            viewModel.onNavigationHandled()
        }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
