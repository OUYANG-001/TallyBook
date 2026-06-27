package com.example.tallybook.presentation.main.add

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.remote.SupabaseAppUserService
import com.example.tallybook.data.remote.SupabaseCloudRecordService
import com.example.tallybook.data.remote.SupabaseReceiptAiService
import com.example.tallybook.data.remote.SupabaseReceiptImageService
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.presentation.feature.budget.SelectExpenseCategoryAdapter
import com.example.tallybook.presentation.main.MainActivity
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.ElementPlusDialog
import com.example.tallybook.utils.ReceiptPhotoLog
import com.example.tallybook.utils.VoiceListeningDialog
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File

class AddFragment : Fragment() {

    private val viewModel: AddViewModel by viewModels {
        val ctx = requireContext().applicationContext
        val db = AppDatabase.getInstance(ctx)
        val owner = AuthPrefs.getSavedUsername(requireContext()).orEmpty()
        val appUserService = SupabaseAppUserService()
        AddViewModelFactory(
            categoryRepository = CategoryRepository(db),
            expenseRecordRepository = ExpenseRecordRepository(db),
            cloudRecordService = SupabaseCloudRecordService(ctx),
            receiptImageService = SupabaseReceiptImageService(ctx),
            receiptAiService = SupabaseReceiptAiService(),
            appUserService = appUserService,
            ownerUsername = owner,
            getCloudAppUserId = {
                AuthPrefs.getCloudAppUserId(ctx, owner)
                    ?: appUserService.ensureAppUserId(owner).getOrNull()
            }
        )
    }

    private lateinit var btnIncome: Button
    private lateinit var btnExpense: Button
    private lateinit var etAmount: EditText
    private lateinit var recyclerCategories: androidx.recyclerview.widget.RecyclerView
    private lateinit var tvDate: TextView
    private lateinit var etNote: EditText
    private lateinit var scrollContent: NestedScrollView
    private lateinit var btnSave: Button
    private lateinit var btnVoiceInput: View
    private lateinit var btnPhotoInput: View
    private lateinit var dateLayout: View

    private val categoryAdapter = SelectExpenseCategoryAdapter { category ->
        viewModel.selectCategory(category)
    }

    private var photoUri: Uri? = null

    private val voicePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceInput()
    }

    private val voiceInputLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val text = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (text.isNotEmpty()) viewModel.applyVoiceInput(text)
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera()
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            photoUri?.let { analyzeReceiptImage(it) }
        }
    }

    private val pickPhotoLauncher = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) analyzeReceiptImage(uri)
    }

    private val pickPhotoFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) analyzeReceiptImage(uri)
    }

    private val pickMultiPhotoLauncher = registerForActivityResult(PickMultipleVisualMedia(20)) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        analyzeReceiptImage(uris.first())
        viewModel.uploadReceiptImages(uris.drop(1))
    }

    private val pickMultiPhotoFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        analyzeReceiptImage(uris.first())
        viewModel.uploadReceiptImages(uris.drop(1))
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_add, container, false)
        initViews(view)
        setupListeners()
        setupRecyclerView()
        observeViewModel()
        return view
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> renderState(state) }
                }
                launch {
                    viewModel.effects.collect { effect -> handleEffect(effect) }
                }
            }
        }
    }

    private fun renderState(state: AddUiState) {
        updateButtonState(state.recordType)
        tvDate.text = state.dateText
        categoryAdapter.submitList(state.categories)
        categoryAdapter.setSelectedCategoryId(state.selectedCategoryId)
        setActionButtonsEnabled(state.actionsEnabled)
    }

    private fun handleEffect(effect: AddUiEffect) {
        when (effect) {
            is AddUiEffect.FillForm -> {
                effect.recordType?.let { updateButtonState(it) }
                effect.amountText?.let { etAmount.setText(it) }
                effect.noteText?.let { etNote.setText(it) }
            }
            AddUiEffect.ResetForm -> {
                etAmount.text.clear()
                etNote.text.clear()
                viewModel.onFormResetAcknowledged()
            }
            AddUiEffect.RequestCloudSync -> {
                (activity as? MainActivity)?.requestCloudSync()
            }
            AddUiEffect.ShowAiSuccessDialog -> showAiAddedSuccessDialog()
            is AddUiEffect.ShowVoiceParseResult -> showVoiceParseResultDialog(effect.ui)
            is AddUiEffect.ShowTip -> ElementPlusDialog.showTip(requireContext(), effect.message)
            AddUiEffect.DismissLoading -> ElementPlusDialog.dismissLoading()
        }
    }

    private fun showVoiceParseResultDialog(ui: ElementPlusDialog.VoiceParseResultUi) {
        if (!isAdded) return
        ElementPlusDialog.showVoiceParseResult(requireContext(), ui)
    }

    private fun initViews(view: View) {
        btnIncome = view.findViewById(R.id.btnIncome)
        btnExpense = view.findViewById(R.id.btnExpense)
        etAmount = view.findViewById(R.id.etAmount)
        recyclerCategories = view.findViewById(R.id.recyclerCategories)
        tvDate = view.findViewById(R.id.tvDate)
        etNote = view.findViewById(R.id.etNote)
        scrollContent = view.findViewById(R.id.addScrollContent)
        btnSave = view.findViewById(R.id.btnSave)
        btnVoiceInput = view.findViewById(R.id.btnVoiceInput)
        btnPhotoInput = view.findViewById(R.id.btnPhotoInput)
        dateLayout = view.findViewById(R.id.dateLayout)
    }

    private fun setupListeners() {
        btnIncome.setOnClickListener { viewModel.setRecordType(0) }
        btnExpense.setOnClickListener { viewModel.setRecordType(1) }
        dateLayout.setOnClickListener { showDatePicker() }
        btnSave.setOnClickListener {
            viewModel.saveRecord(
                amountStr = etAmount.text.toString().trim(),
                note = etNote.text.toString()
            )
        }
        btnVoiceInput.setOnClickListener { ensureVoicePermissionThenStart() }
        btnPhotoInput.setOnClickListener { showPhotoInputChooser() }
        setupInputScrollBehavior()
    }

    private fun setupInputScrollBehavior() {
        listOf(etAmount, etNote).forEach { field ->
            field.setOnFocusChangeListener { target, hasFocus ->
                if (hasFocus) scrollToInput(target)
            }
        }
    }

    private fun scrollToInput(target: View) {
        scrollContent.post {
            val rect = Rect()
            target.getDrawingRect(rect)
            scrollContent.offsetDescendantRectToMyCoords(target, rect)
            val offset = (24 * resources.displayMetrics.density).toInt()
            scrollContent.smoothScrollTo(0, (rect.top - offset).coerceAtLeast(0))
        }
    }

    private fun setupRecyclerView() {
        recyclerCategories.layoutManager = GridLayoutManager(requireContext(), 4)
        recyclerCategories.adapter = categoryAdapter
    }

    private fun showPhotoInputChooser() {
        ElementPlusDialog.showPhotoSourceChooser(requireContext()) { source ->
            when (source) {
                ElementPlusDialog.PhotoSource.CAMERA -> ensureCameraPermissionThenStart()
                ElementPlusDialog.PhotoSource.SINGLE_ALBUM -> pickSingleImageFromGallery()
                ElementPlusDialog.PhotoSource.MULTI_ALBUM -> pickMultipleImagesFromGallery()
            }
        }
    }

    private fun pickSingleImageFromGallery() {
        if (PickVisualMedia.isPhotoPickerAvailable(requireContext())) {
            pickPhotoLauncher.launch(
                PickVisualMediaRequest.Builder()
                    .setMediaType(PickVisualMedia.ImageOnly)
                    .build()
            )
        } else {
            pickPhotoFallbackLauncher.launch("image/*")
        }
    }

    private fun pickMultipleImagesFromGallery() {
        if (PickVisualMedia.isPhotoPickerAvailable(requireContext())) {
            pickMultiPhotoLauncher.launch(
                PickVisualMediaRequest.Builder()
                    .setMediaType(PickVisualMedia.ImageOnly)
                    .build()
            )
        } else {
            pickMultiPhotoFallbackLauncher.launch("image/*")
        }
    }

    private fun ensureCameraPermissionThenStart() {
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun showDatePicker() {
        val (year, month, day) = viewModel.pickerDate()
        DatePickerDialog(
            requireContext(),
            { _, y, m, d -> viewModel.setDate(y, m, d) },
            year, month, day
        ).show()
    }

    private fun updateButtonState(currentType: Int) {
        val unselectedTextColor = Color.parseColor("#142025")
        btnIncome.backgroundTintList = null
        btnExpense.backgroundTintList = null
        if (currentType == 0) {
            btnIncome.setBackgroundResource(R.drawable.toggle_selected_bg)
            btnIncome.setTextColor(Color.WHITE)
            btnExpense.setBackgroundResource(R.drawable.toggle_unselected_bg)
            btnExpense.setTextColor(unselectedTextColor)
        } else {
            btnExpense.setBackgroundResource(R.drawable.toggle_selected_bg)
            btnExpense.setTextColor(Color.WHITE)
            btnIncome.setBackgroundResource(R.drawable.toggle_unselected_bg)
            btnIncome.setTextColor(unselectedTextColor)
        }
    }

    private fun ensureVoicePermissionThenStart() {
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoiceInput()
        else voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startVoiceInput() {
        VoiceListeningDialog.show(
            context = requireContext(),
            onResult = { text -> viewModel.applyVoiceInput(text) },
            onNeedSystemFallback = { startSystemVoiceInput() }
        )
    }

    /** 应用内 [SpeechRecognizer] 不可用时的降级路径，界面由系统/OEM 提供。 */
    private fun startSystemVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说：今天购物花费100块")
        }
        try {
            voiceInputLauncher.launch(intent)
        } catch (_: Exception) {
        }
    }

    private fun startCamera() {
        val file = File(requireContext().cacheDir, "tally_photo_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            file
        )
        photoUri = uri
        try {
            takePictureLauncher.launch(uri)
        } catch (_: Exception) {
        }
    }

    private fun analyzeReceiptImage(uri: Uri) {
        if (!isAdded) return
        ElementPlusDialog.showLoading(requireContext(), "正在分析图中内容")
        viewLifecycleOwner.lifecycleScope.launch {
            val log = ReceiptPhotoLog.start("拍照AI-OCR")
            val ocrText = withContext(Dispatchers.Default) { recognizeText(uri, log) }
            viewModel.processReceiptImage(ocrText, uri)
        }
    }

    private fun showAiAddedSuccessDialog() {
        if (!isAdded) return
        ElementPlusDialog.showMessage(
            context = requireContext(),
            title = "添加成功",
            message = "AI 识别结果已成功添加到云端账单，可在首页与账单页查看。",
            confirmText = "知道了",
            showSuccessIcon = true
        )
    }

    private fun setActionButtonsEnabled(enabled: Boolean) {
        btnSave.isEnabled = enabled
        btnVoiceInput.isEnabled = enabled
        btnPhotoInput.isEnabled = enabled
        val alpha = if (enabled) 1f else 0.6f
        btnSave.alpha = alpha
        btnVoiceInput.alpha = alpha
        btnPhotoInput.alpha = alpha
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun recognizeText(uri: Uri, log: ReceiptPhotoLog.Session): String {
        val resolver = requireContext().contentResolver
        val stream = resolver.openInputStream(uri)
        if (stream == null) {
            log.step("ocr_open_stream", "failed=null_stream")
            return ""
        }
        val bitmap = stream.use { BitmapFactory.decodeStream(it) }
        if (bitmap == null) {
            log.step("ocr_decode_bitmap", "failed=decode_null")
            return ""
        }
        log.step("ocr_decode_bitmap", "${bitmap.width}x${bitmap.height}")
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val task = recognizer.process(image)
        val text = suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { visionText ->
                cont.resume(visionText.text ?: "") {}
            }
            task.addOnFailureListener { e ->
                log.step("ocr_mlkit", "failed=${e.message}")
                cont.resume("") {}
            }
        }
        log.step("ocr_mlkit", "chars=${text.length}")
        return text
    }
}
