package com.example.tallybook.presentation.feature.feedback

import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.data.remote.SupabaseFeedbackService
import com.example.tallybook.databinding.ActivityWentifankuiBinding
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch

class FeedbackActivity : AppCompatActivity() {

    private lateinit var binding: ActivityWentifankuiBinding
    private val selectedUris = mutableListOf<Uri>()

    private val viewModel: FeedbackViewModel by viewModels {
        FeedbackViewModelFactory(
            feedbackService = SupabaseFeedbackService(this),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    private val pickImagesLauncher = registerForActivityResult(PickMultipleVisualMedia(5)) { uris ->
        applyPickedImages(uris)
    }

    private val pickImagesFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        applyPickedImages(uris.orEmpty())
    }

    private fun applyPickedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        selectedUris.clear()
        selectedUris.addAll(uris.take(5))
        (binding.recyclerFeedbackImages.adapter as? ImagePreviewAdapter)?.submit(selectedUris.toList())
        updateCount()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityWentifankuiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(0, bars.top, 0, 0)
            insets
        }

        binding.topBar.title.text = "问题反馈"
        binding.topBar.back.setOnClickListener { finish() }

        binding.rbRating.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }

        binding.recyclerFeedbackImages.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.recyclerFeedbackImages.adapter = ImagePreviewAdapter()
        updateCount()

        binding.btnPickImages.setOnClickListener {
            pickImagesFromGallery()
        }

        binding.btnSubmitFeedback.setOnClickListener {
            viewModel.submit(
                content = binding.etFeedbackContent.text?.toString().orEmpty(),
                rating = binding.rbRating.rating.toInt(),
                contact = binding.etContact.text?.toString(),
                imageUris = selectedUris.toList()
            )
        }

        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> renderState(state) }
                }
                launch {
                    viewModel.effects.collect { effect -> handleEffect(effect) }
                }
            }
        }
    }

    private fun renderState(state: FeedbackUiState) {
        binding.btnSubmitFeedback.isEnabled = !state.submitting
        binding.btnPickImages.isEnabled = !state.submitting
        binding.btnSubmitFeedback.alpha = if (state.submitting) 0.6f else 1f
        binding.progressSubmit.visibility = if (state.submitting) View.VISIBLE else View.GONE
        binding.tvSubmitHint.text = state.hintText
    }

    private fun handleEffect(effect: FeedbackUiEffect) {
        when (effect) {
            is FeedbackUiEffect.ValidationError -> {
                binding.tvSubmitHint.text = effect.message
            }
            FeedbackUiEffect.SubmitSuccess -> finish()
            is FeedbackUiEffect.SubmitFailed -> {
                binding.tvSubmitHint.text = "提交失败：${effect.message}"
            }
        }
    }

    private fun pickImagesFromGallery() {
        if (PickVisualMedia.isPhotoPickerAvailable(this)) {
            pickImagesLauncher.launch(
                PickVisualMediaRequest.Builder()
                    .setMediaType(PickVisualMedia.ImageOnly)
                    .build()
            )
        } else {
            pickImagesFallbackLauncher.launch("image/*")
        }
    }

    private fun updateCount() {
        binding.tvImageCount.text = "${selectedUris.size}/5"
    }

    private class ImagePreviewAdapter : RecyclerView.Adapter<ImagePreviewAdapter.VH>() {
        private var items: List<Uri> = emptyList()

        fun submit(newItems: List<Uri>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): VH {
            val iv = ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(80, 80).also { lp -> lp.marginEnd = 12 }
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0xFFECE0A2.toInt())
            }
            return VH(iv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.imageView.setImageURI(items[position])
        }

        class VH(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)
    }
}
