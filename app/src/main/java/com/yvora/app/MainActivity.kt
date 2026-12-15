package com.yvora.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : LocalizedActivity() {

    private var renderedArabic=false
    private lateinit var txtOverlay: TextView
    private lateinit var txtAccessibility: TextView
    private lateinit var txtStatus: TextView
    private lateinit var txtEngineState: TextView
    private lateinit var txtResultRate: TextView
    private lateinit var txtFrameAge: TextView
    private lateinit var txtProfile: TextView
    private lateinit var calibrationView: CalibrationView
    private lateinit var rangeSummary: TextView
    private lateinit var calibrationStatus: TextView
    private lateinit var detailStatus: TextView
    private lateinit var widthSeek: SeekBar
    private lateinit var heightSeek: SeekBar
    private lateinit var centerXSeek: SeekBar
    private lateinit var centerYSeek: SeekBar
    private lateinit var distanceSwitch: Switch
    private lateinit var safeSwitch: Switch
    private var restoringRange = false
    private var ranges=HandRanges()
    private var selectedHand=0
    private lateinit var linkSwitch:Switch
    private lateinit var handPicker:android.widget.Spinner
    private lateinit var autoButton:Button
    private var neuralRecording = false
    private var neuralCapturePoll: Runnable? = null
    private var neuralWorker: Thread? = null
    private var capturing=false
    private var lastSampleUpdate = -1000L
    private var lastUiUpdate = -1000L
    private var previousStatus = ""
    private fun tint(id: Int) = ContextCompat.getColor(this, id)
    private lateinit var btnOverlay: Button
    private lateinit var btnAccessibility: Button
    private lateinit var btnStart: Button
    private lateinit var btnRunBg: Button
    private lateinit var btnStop: Button
    private lateinit var btnTestUp: Button
    private lateinit var btnTestDown: Button
    private lateinit var btnTestTap: Button

    companion object {
        private const val CAMERA_CODE = 100
        private const val OVERLAY_CODE = 101
    }

    // StatusListener with 4 parameters matching YvoraService.StatusListener

    private val statusListener = object : YvoraService.StatusListener {
        override fun onStatus(
            handDetected: Boolean,
            gesture: String,
            isTapPinching: Boolean,
            isGestureMode: Boolean,
            debugInfo: String
        ) {
            runOnUiThread {
                val service = YvoraService.instance ?: return@runOnUiThread
                val mode = when {
                    service.pauseReason != null -> service.pauseReason!!
                    !handDetected -> localized("Searching for hand","البحث عن اليد")
                    service.isCalibrating -> localized("Safe calibration • Gestures disabled","معايرة آمنة • الإيماءات معطّلة")
                    service.gestureDispatch == "Dragging: touch held" && isTapPinching -> localized("Dragging • Open fingers to drop","سحب • افتح الأصابع للإفلات")
                    isTapPinching -> localized("Pinch held","قرص مستمر")
                    isGestureMode -> localized("Gesture armed","الإيماءة جاهزة")
                    else -> localized("Pointer tracking","تتبع المؤشر")
                }
                val summary = localized("$mode • Last: $gesture","${uiStatus(mode)} • آخر أمر: ${uiStatus(gesture)}")
                val now = SystemClock.uptimeMillis()
                if (now - lastSampleUpdate >= 250L) {
                    lastSampleUpdate = now
                    calibrationView.setSamples(service.sampleX(0),service.sampleY(0),
                        service.sampleX(1),service.sampleY(1),service.analysisWidth,service.analysisHeight)
                    val x=service.sampleX(selectedHand);val y=service.sampleY(selectedHand)
                    if(capturing && !service.captureActive()) {
                        capturing=false;autoButton.text=localized("Start auto calibration","بدء المعايرة التلقائية")
                        calibrationStatus.text=localized("Capture expired or interrupted. Try again.","انتهت مهلة التسجيل أو انقطع. حاول مجددًا.")
                    } else calibrationStatus.text=if(capturing) localized("Move selected open palm to comfortable X/Y extremes. Samples: ${service.captureCount()}","حرّك الكف المفتوح المحدد إلى حدود X/Y المريحة. العينات: ${service.captureCount()}")
                        else if(x.isFinite() && y.isFinite()) localized("Selected hand • ${(x*100).toInt()}% X / ${(y*100).toInt()}% Y","اليد المحددة • ${(x*100).toInt()}% X / ${(y*100).toInt()}% Y")
                        else localized("Selected hand not detected","لم تُرصد اليد المحددة")
                    detailStatus.text = if (distanceSwitch.isChecked != service.usingDistanceDetail)
                        localized("Stop and restart engine to apply detail mode.","أوقف المحرك وأعد تشغيله لتطبيق وضع التفاصيل.")
                        else if (service.analysisWidth > 0)
                            localized("Active analysis: ${service.analysisWidth} × ${service.analysisHeight}","دقة التحليل النشط: ${service.analysisWidth} × ${service.analysisHeight}")
                        else localized("Waiting for camera.","بانتظار الكاميرا.")
                }
                if (summary != previousStatus || now - lastUiUpdate >= 250L) {
                    previousStatus = summary
                    lastUiUpdate = now
                    txtEngineState.text = if (service.pauseReason != null) localized("Paused","متوقف مؤقتًا") else if (handDetected) localized("Tracking active","التتبع نشط") else localized("Searching","جاري البحث")
                    txtEngineState.setTextColor(tint(if (handDetected) R.color.accent_green else R.color.accent))
                    val rehearsal = service.neuralShadowSnapshot()?.let { shadow ->
                        "\n"+localized("Virtual page: ","الصفحة الافتراضية: ")+shadow.rehearsalPage+"/5 | "+localized("Proposals: ","المقترحات: ")+shadow.fusionCandidates
                    } ?: ""
                    txtStatus.text = "$summary\n${uiStatus(debugInfo)}\n${uiStatus(service.gestureDispatch)}"+rehearsal
                    val rate = service.resultRate
                    txtResultRate.text = if (rate > 0f) String.format(java.util.Locale.ROOT, "%.1f", rate) + " /s" else "—"
                    txtFrameAge.text = if (service.frameAgeMs >= 0) "${service.frameAgeMs} ms" else "—"
                    txtProfile.text = uiStatus(service.powerStatus)
                    btnStart.text = localized("ENGINE\nACTIVE","المحرك\nنشط")
                }
            }
        }

        override fun onStopped() {
            runOnUiThread { updateStatuses();cancelCaptureUi();calibrationView.setSamples(Float.NaN,Float.NaN,Float.NaN,Float.NaN,0,0) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderedArabic=AppLanguage.arabic
        setContentView(R.layout.activity_main)
        findViewById<Button>(R.id.btnLanguage).setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(localized("App language","لغة التطبيق"))
                .setSingleChoiceItems(arrayOf("English","العربية"),if(AppLanguage.arabic) 1 else 0) { dialog,which ->
                    dialog.dismiss()
                    if(AppLanguage.select(this,which==1)) recreate()
                }.setNegativeButton(localized("Cancel","إلغاء"),null).show()
        }
        bindViews()
        setupButtons()
        setupCalibration()
        setupNeuralCapture()
        findViewById<Switch>(R.id.switchResponsiveCursor).apply {
            isChecked=CameraSettings.readResponsive(this@MainActivity)
            setOnCheckedChangeListener { _,enabled->
                CameraSettings.saveResponsive(this@MainActivity,enabled)
                toast(localized("Restart engine to apply cursor performance mode.","أعد تشغيل المحرك لتطبيق وضع أداء المؤشر."))
            }
        }
        findViewById<Switch>(R.id.switchDualHand).apply {
            isChecked=CameraSettings.readDualHand(this@MainActivity)
            setOnCheckedChangeListener { _, enabled -> CameraSettings.saveDualHand(this@MainActivity,enabled) }
        }
        findViewById<android.widget.Spinner>(R.id.spinnerDualMode).apply {
            adapter=android.widget.ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,
                listOf(localized("Normal gestures","الإيماءات العادية"),localized("Zoom only (experimental)","التكبير فقط (تجريبي)"),localized("Rotate only (experimental)","التدوير فقط (تجريبي)"),localized("Custom trajectories (experimental)","مسارات مخصصة (تجريبي)")))
            setSelection(CameraSettings.readDualMode(this@MainActivity).ordinal)
            onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:android.view.View?,position:Int,id:Long) {
                    val selected=DualMode.values()[position]
                    if(CameraSettings.readDualMode(this@MainActivity)!=selected) {
                        CameraSettings.saveDualMode(this@MainActivity,selected)
                        toast(localized("Stop and restart engine to apply. Zoom and rotation require dual hands.","أعد تشغيل المحرك للتطبيق. التكبير والتدوير يتطلبان اليدين."))
                    }
                }
            }
        }
        findViewById<Switch>(R.id.switchAssistIntent).apply {
            isChecked=CameraSettings.readAssist(this@MainActivity)
            setOnCheckedChangeListener { _,enabled -> CameraSettings.saveAssist(this@MainActivity,enabled) }
        }
        findViewById<android.widget.Spinner>(R.id.spinnerAssistLevel).apply {
            adapter=android.widget.ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,
                listOf(localized("Fewer false swipes","تقليل السحب الخاطئ"),localized("Balanced","متوازن"),localized("More flexible swipes","سحب أكثر مرونة")))
            setSelection(CameraSettings.readAssistLevel(this@MainActivity)+1)
            onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:android.view.View?,position:Int,id:Long) {
                    CameraSettings.saveAssistLevel(this@MainActivity,position-1)
                }
            }
        }
        findViewById<Button>(R.id.btnTrajectoryStudio).setOnClickListener { startActivity(Intent(this,TrajectoryStudioActivity::class.java)) }
        findViewById<Button>(R.id.btnPersonalStudio).setOnClickListener { startActivity(Intent(this,PersonalGestureActivity::class.java)) }
        findViewById<Button>(R.id.btnFuzzyLab).setOnClickListener { startActivity(Intent(this,FuzzyLabActivity::class.java)) }
        findViewById<Button>(R.id.btnAiCore).setOnClickListener { startActivity(Intent(this, AiLabActivity::class.java)) }
        findViewById<Button>(R.id.btnTutorial).setOnClickListener {
            startActivity(Intent(this,TutorialActivity::class.java))
        }
        if(savedInstanceState==null && !TutorialPrefs.seen(this)) {
            startActivity(Intent(this,TutorialActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        if(renderedArabic!=AppLanguage.arabic){recreate();return}
        distanceSwitch.isChecked = CameraSettings.readDetail(this) == CameraDetail.DISTANCE
        updateStatuses()
        YvoraService.statusListener = statusListener
        YvoraService.instance?.let { safeSwitch.isChecked = it.isCalibrating }
    }

    override fun onPause() {
        super.onPause()
        neuralWorker?.interrupt()
        neuralWorker = null
        YvoraService.instance?.finishNeuralTrial("activity_paused")
        YvoraService.instance?.stopNeuralShadow()
        YvoraService.instance?.cancelNeuralCapture()
        neuralRecording = false
        neuralCapturePoll?.let { findViewById<Button>(R.id.btnNeuralCapture).removeCallbacks(it) }
        neuralCapturePoll = null
        findViewById<Button>(R.id.btnNeuralCapture).text = localized("Neural training samples","عينات التدريب العصبي")
        cancelCaptureUi()
        if (safeSwitch.isChecked) {
            // Keep input suppressed until the user explicitly exits safe mode or stops.
            YvoraService.instance?.setCalibrationMode(true)
        }
        YvoraService.statusListener = null
    }

    private fun setupNeuralCapture() {
        val button = findViewById<Button>(R.id.btnNeuralCapture)
        val store = AdaptiveStore(this)
        val title = localized("Neural training samples","عينات التدريب العصبي")
        button.text = title
        fun share(text: String) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_TEXT,text)
            }, title))
        }
        fun review(sample: NeuralSample, validation: Boolean, test: Boolean) {
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setMessage(localized("Save four numeric features, class and split locally?","حفظ الخصائص الرقمية الأربع والفئة ومجموعة البيانات محلياً؟"))
                    .setPositiveButton(localized("Save","حفظ")) { _,_ ->
                        runCatching { if(test) store.appendTest(sample) else store.append(sample,validation) }.onSuccess { saved ->
                            toast(if(saved) localized("Sample saved","تم حفظ العينة") else localized("Duplicate, frozen dataset or storage limit reached.","عينة مكررة أو مجموعة مجمّدة أو ممتلئة."))
                        }.onFailure { toast(localized("Unable to save sample","تعذر حفظ العينة")) }
                    }.setNegativeButton(localized("Discard","تجاهل"),null).show()
        }
        fun startCapture(label: Int, validation: Boolean, test: Boolean = false) {
            val available = runCatching { if(test) store.current()!=null else store.testExamples().isEmpty() }.getOrDefault(false)
            if (!available) {
                toast(localized("Save a model first, or clear independent test data before further training.","احفظ نموذجاً أولاً، أو امسح الاختبار المستقل قبل متابعة التدريب.")); return
            }
            val service = YvoraService.instance
            if (service == null || !safeSwitch.isChecked || !service.isCalibrating ||
                !service.startNeuralCapture(selectedHand,label)) {
                toast(localized("Start engine and enable safe calibration first.","شغّل المحرك وفعّل المعايرة الآمنة أولاً."))
                return
            }
            neuralRecording = true
            val poll = object : Runnable {
                override fun run() {
                    if (neuralCapturePoll !== this || !neuralRecording) return
                    val state = if (YvoraService.instance === service && safeSwitch.isChecked)
                        service.neuralCaptureState() else NeuralCaptureState.CANCELLED
                    when(state) {
                        NeuralCaptureState.COUNTDOWN -> {
                            val seconds = (service.neuralCaptureCountdown()+999)/1000
                            button.text = localized("Get ready: "+seconds+" (tap to cancel)","استعد: "+seconds+" (اضغط للإلغاء)")
                        }
                        NeuralCaptureState.WAITING_HAND -> button.text = localized("Show selected hand (tap to cancel)","أظهر اليد المحددة (اضغط للإلغاء)")
                        NeuralCaptureState.RECORDING -> {
                            val frames = service.neuralCaptureFrameCount()
                            button.text = localized("Move NOW • "+frames+" frames","حرّك إيدك الآن • "+frames+" إطارات")
                        }
                        else -> {
                            neuralCapturePoll = null
                            neuralRecording = false
                            button.text = title
                            val sample = if (state == NeuralCaptureState.COMPLETE) service.finishNeuralCapture() else null
                            val failure = service.neuralCaptureFailureReason()
                            val frames = service.neuralCaptureFrameCount()
                            service.cancelNeuralCapture()
                            if(sample != null) review(sample,validation,test)
                            else toast(when(state) {
                                NeuralCaptureState.TIMEOUT -> localized("No complete sample in 8 seconds. Check hand visibility.","لم تكتمل العينة خلال 8 ثوانٍ. تأكد من ظهور اليد.")
                                NeuralCaptureState.INVALID -> when(failure) {
                                    "hand_lost" -> localized("Selected hand lost. Keep it visible.","اختفى تتبّع اليد المحددة. أبقِها واضحة.")
                                    "stale_frame" -> localized("Camera result arrived too late.","تأخرت نتيجة الكاميرا.")
                                    "frame_gap_or_invalid" -> localized("Frame gap too large or invalid landmarks. Frames: "+frames,"الفاصل بين الإطارات كبير أو نقاط اليد غير صالحة. الإطارات: "+frames)
                                    "insufficient_frames" -> localized("Too few frames within capture window. Frames: "+frames,"عدد الإطارات غير كافٍ ضمن مهلة التسجيل. الإطارات: "+frames)
                                    else -> localized("Invalid sample. Frames: "+frames,"عينة غير صالحة. الإطارات: "+frames)
                                }
                                else -> localized("Capture cancelled or engine unavailable.","تم إلغاء التسجيل أو المحرك غير متاح.")
                            })
                            return
                        }
                    }
                    button.postDelayed(this,50L)
                }
            }
            neuralCapturePoll = poll
            poll.run()
        }
        fun train() {
            if (YvoraService.instance != null) {
                toast(localized("Stop the engine before local training.","أوقف المحرك قبل التدريب المحلي."))
                return
            }
            val snapshot = runCatching { check(store.testExamples().isEmpty()); store.examples() to store.current() }.getOrElse {
                toast(localized("Unable to read training data or model.","تعذّر قراءة البيانات أو النموذج."))
                return
            }
            button.text = localized("Training locally…","التدريب المحلي…")
            val worker = Thread {
                val self = Thread.currentThread()
                val result = runCatching { AdaptiveLearning.train(snapshot.first,snapshot.second) }
                runOnUiThread {
                    if (neuralWorker !== self) return@runOnUiThread
                    neuralWorker = null
                    button.text = title
                    if (YvoraService.instance != null) {
                        toast(localized("Training discarded because engine restarted.","تم تجاهل التدريب لأن المحرك أُعيد تشغيله."))
                        return@runOnUiThread
                    }
                    result.onSuccess { trained ->
                        val saved = trained.accepted && runCatching { store.promote(trained) }.isSuccess
                        val accuracy = (100*trained.metrics.accuracy).toInt()
                        val recalls = trained.metrics.recall.joinToString(" / ") { (it*100).toInt().toString()+"%" }
                        val status = if(saved) localized("Experimental model saved.","تم حفظ النموذج التجريبي.")
                            else localized("Candidate not saved; existing model unchanged.","لم يُحفظ النموذج الجديد؛ النموذج السابق لم يتغير.")
                        androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle(status)
                            .setMessage(localized("Validation accuracy: $accuracy%. Recall (other/right/left): $recalls. No neural gesture dispatch.",
                                "دقة التحقق: $accuracy%. استدعاء الفئات (أخرى/يمين/يسار): $recalls. التنفيذ العصبي معطّل."))
                            .setPositiveButton(localized("OK","حسناً"),null).show()
                    }.onFailure {
                        toast(localized("Training failed. Need 10 distinct training and 5 validation samples per class, valid data and model.",
                            "تعذّر التدريب. يلزم 10 عينات تدريب و5 تحقق مختلفة لكل فئة وبيانات ونموذج صالحان."))
                    }
                }
            }
            neuralWorker = worker
            worker.start()
        }
        button.setOnClickListener {
            if (neuralWorker != null) return@setOnClickListener
            if (neuralRecording) {
                neuralCapturePoll?.let { button.removeCallbacks(it) }
                neuralCapturePoll = null
                neuralRecording = false
                YvoraService.instance?.cancelNeuralCapture()
                button.text = title
                toast(localized("Capture cancelled.","تم إلغاء التسجيل."))
                return@setOnClickListener
            }
            val samples = runCatching { store.examples() }.getOrElse {
                toast(localized("Cannot read dataset.","تعذّرت قراءة البيانات.")); return@setOnClickListener
            }
            val counts = (0..2).joinToString(" / ") { k -> samples.count { it.label==k && !it.validation }.toString()+":"+samples.count { it.label==k && it.validation } }
            val choices = arrayOf(localized("Record training example","تسجيل عينة تدريب"),
                localized("Record separate validation example","تسجيل عينة تحقق منفصلة"),
                localized("Train locally (engine stopped)","تدريب محلي (المحرك متوقف)"),
                localized("Share V3 CSV","مشاركة CSV الإصدار الثالث"),
                localized("Delete V3 samples and model","حذف عينات ونموذج الإصدار الثالث"),
                localized("Share legacy V1 CSV","مشاركة CSV الإصدار الأول"),
                localized("Delete legacy V1 samples","حذف عينات الإصدار الأول"),
                localized("Start shadow comparison","بدء المقارنة العصبية الصامتة"),
                localized("View and stop shadow comparison","عرض وإيقاف المقارنة الصامتة"),
                localized("Share legacy V2 CSV","مشاركة CSV الإصدار الثاني"),
                localized("Delete legacy V2 samples and model","حذف عينات ونموذج الإصدار الثاني"),
                localized("Record independent test window","تسجيل عينة اختبار مستقل"),
                localized("Evaluate frozen model (engine stopped)","تقييم النموذج المجمّد (المحرك متوقف)"),
                localized("Share independent test CSV","مشاركة CSV الاختبار المستقل"),
                localized("Delete independent test set","حذف مجموعة الاختبار المستقل"),
                localized("Start device performance trial","بدء اختبار أداء الهاتف"),
                localized("View and share performance report","عرض ومشاركة تقرير الأداء"))
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(localized("Train:validation by class (other/right/left): $counts. Record validation in separate sessions. Choose a class, keep your hand visible, wait for the 2s countdown and move when recording starts. Recording finishes automatically.",
                    "تدريب:تحقق لكل فئة (أخرى/يمين/يسار): $counts. سجّل التحقق بجلسات منفصلة. اختر الفئة وأبقِ اليد واضحة، انتظر العد التنازلي لثانيتين وتحرّك عند بدء التسجيل. ينتهي التسجيل تلقائياً."))
                .setItems(choices) { _, choice ->
                    when (choice) {
                        0,1,11 -> androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle(localized("Choose class","اختر الفئة"))
                            .setItems(arrayOf(localized("Other movement","حركة أخرى"),localized("Right swipe","سحب لليمين"),localized("Left swipe","سحب لليسار"))) { _, label ->
                                startCapture(label,choice==1,choice==11)
                            }.setNegativeButton(localized("Cancel","إلغاء"),null).show()
                        2 -> train()
                        15 -> {
                            val service=YvoraService.instance
                            if(service==null || !service.startNeuralTrial())
                                toast(localized("Use normal safe calibration, a cool device, and a ready camera. Stop other trials first.",
                                    "فعّل المعايرة الآمنة والوضع العادي وانتظر الكاميرا. أوقف الاختبارات الأخرى أولاً."))
                            else toast(localized("Performance trial started. Keep the scene and settings fixed.",
                                "بدأ اختبار الأداء. حافظ على المشهد والإعدادات نفسها."))
                        }
                        16 -> {
                            val report=YvoraService.instance?.finishNeuralTrial()
                            if(report==null) toast(localized("No report available in this engine session.","لا يوجد تقرير في جلسة المحرك الحالية."))
                            else androidx.appcompat.app.AlertDialog.Builder(this)
                                .setTitle(localized("Device performance report","تقرير أداء الهاتف"))
                                .setMessage(report)
                                .setPositiveButton(localized("Share","مشاركة")) { _,_ -> share(report) }
                                .setNegativeButton(localized("Close","إغلاق"),null).show()
                        }
                        12 -> {
                            if(YvoraService.instance!=null) {
                                toast(localized("Stop the engine first.","أوقف المحرك أولاً."))
                            } else runCatching { store.evaluateTest() }.onSuccess { report ->
                                val matrix=report.matrix.joinToString("\n"){it.joinToString(" | ")}
                                val accuracy=(100*report.accuracy).toInt()
                                val recall=report.recall.joinToString(" / "){(100*it).toInt().toString()+"%"}
                                val falseRate=(100*report.falseSwipeRate).toInt()
                                val missedRate=(100*report.missedSwipeRate).toInt()
                                val screen=NeuralReleaseGate.assess(report)
                                val readiness=if(screen.passesClassifierScreen) localized("Classifier screen passed; physical-device approval still required.","اجتاز فحص المصنّف؛ لا يزال اختبار الهاتف مطلوباً.") else localized("Classifier screen blocked: ","فحص المصنّف لم يجتز: ")+screen.issues.joinToString(", "){ issue ->
                                    when(issue) {
                                        ReadinessIssue.INVALID_REPORT -> localized("invalid report","تقرير غير صالح")
                                        ReadinessIssue.INSUFFICIENT_TEST -> localized("need 100 other + 50 per direction","يلزم 100 أخرى و50 لكل اتجاه")
                                        ReadinessIssue.LOW_RECALL -> localized("recall below 95%","استدعاء أقل من 95%")
                                        ReadinessIssue.FALSE_SWIPE -> localized("false swipe","سحب خاطئ")
                                        ReadinessIssue.WRONG_DIRECTION -> localized("wrong direction","اتجاه خاطئ")
                                        ReadinessIssue.MISSED_SWIPE -> localized("missed swipes above 5%","سحب مفقود فوق 5%")
                                    }
                                }
                                val details=localized("Rows: actual other/right/left. Columns: other/right/left/abstain.",
                                    "الصفوف: أخرى/يمين/يسار فعلياً. الأعمدة: أخرى/يمين/يسار/امتناع.")
                                val summary=localized("Windows: "+report.total+" | Accuracy: "+accuracy+"% | Recall: "+recall+
                                    "\nFalse swipe: "+falseRate+"% | Missed: "+missedRate+"% | Wrong direction: "+report.wrongDirection+
                                    "\nAbstained: "+report.abstained+"\nClassifier only; no dispatch approval.",
                                    "العينات: "+report.total+" | الدقة: "+accuracy+"% | الاستدعاء: "+recall+
                                    "\nسحب خاطئ: "+falseRate+"% | مفقود: "+missedRate+"% | اتجاه خاطئ: "+report.wrongDirection+
                                    "\nامتناع: "+report.abstained+"\nتقييم المصنّف فقط؛ ليس تصريحاً بالتنفيذ.")
                                androidx.appcompat.app.AlertDialog.Builder(this).setTitle(localized("Independent evaluation","التقييم المستقل"))
                                    .setMessage(details+"\n"+matrix+"\n"+summary+"\n"+readiness)
                                    .setPositiveButton(localized("OK","حسناً"),null).show()
                            }.onFailure { toast(localized("Need a saved model and 20 separate test windows per class.","يلزم نموذج محفوظ و20 عينة اختبار منفصلة لكل فئة.")) }
                        }
                        13 -> runCatching { store.exportTest() }.onSuccess { share(it) }
                            .onFailure { toast(localized("Export failed","تعذّر التصدير")) }
                        14 -> androidx.appcompat.app.AlertDialog.Builder(this)
                            .setMessage(localized("Delete independent tests and unlock training? Collect a fresh test set after retraining.","حذف الاختبار المستقل وإتاحة التدريب؟ سجّل اختباراً جديداً بعد إعادة التدريب."))
                            .setPositiveButton(localized("Delete","حذف")) { _,_ -> store.clearTest() }
                            .setNegativeButton(localized("Cancel","إلغاء"),null).show()
                        7 -> {
                            val service = YvoraService.instance
                            val model = runCatching { store.current() }.getOrNull()
                            if (model == null) toast(localized("Train and save an experimental model first.","درّب واحفظ نموذجاً تجريبياً أولاً."))
                            else if (service == null || !safeSwitch.isChecked || !service.startNeuralShadow(selectedHand,model))
                                toast(localized("Requires running engine, normal mode, safe calibration and cool device.","يلزم تشغيل المحرك والوضع العادي والمعايرة الآمنة وحرارة مناسبة."))
                            else toast(localized("Shadow active; move selected hand. No gestures dispatched.","المراقبة الصامتة نشطة؛ حرّك اليد المحددة. لا تُنفذ أوامر."))
                        }
                        8 -> {
                            val service = YvoraService.instance
                            val report = service?.neuralShadowSnapshot()
                            service?.stopNeuralShadow()
                            if(report==null) toast(localized("No active shadow session.","لا توجد جلسة مراقبة نشطة."))
                            else {
                                val counts = listOf(report.compared,report.agreed,report.disagreed,report.abstained,report.skipped).joinToString(" / ")
                                val times = listOf(report.meanMicros,report.maxMicros).joinToString(" / ")
                                val fusion = listOf(report.fusionCandidates,report.fusionRejected).joinToString(" / ")
                                val budget = report.budgetExceeded
                                val page = report.rehearsalPage
                                val halted = if (report.budgetHalted) localized("paused; restart required","متوقف؛ يلزم إعادة البدء") else localized("active","نشط")
                                androidx.appcompat.app.AlertDialog.Builder(this)
                                    .setTitle(localized("Shadow comparison stopped","تم إيقاف المقارنة الصامتة"))
                                    .setMessage(localized("Compared / agreed / disagreed / abstained / skipped: $counts\nMean / max prediction time (microseconds): $times\nFusion proposed / rejected: $fusion\nPrediction budget overruns: $budget ($halted)\nVirtual page: $page/5. No real gestures.\nAgreement is not accuracy.",
                                        "مقارنة / اتفاق / اختلاف / امتناع / تجاوز: $counts\nمتوسط / أقصى زمن للتنبؤ (ميكروثانية): $times\nمقترحات الدمج / المرفوضة: $fusion\nتجاوزات ميزانية التنبؤ: $budget ($halted)\nالصفحة الافتراضية: $page/5. لا أوامر فعلية.\nالاتفاق ليس دقة فعلية."))
                                    .setPositiveButton(localized("OK","حسناً"),null).show()
                            }
                        }
                        3,5,9 -> runCatching { when(choice) { 3 -> store.export(); 9 -> AdaptiveStore(this,2).export(); else -> NeuralDataset(this).export() } }.onSuccess { share(it) }
                            .onFailure { toast(localized("Export failed","تعذّر التصدير")) }
                        4,6,10 -> androidx.appcompat.app.AlertDialog.Builder(this)
                            .setMessage(localized("Delete selected data permanently?","حذف البيانات المحددة نهائياً؟"))
                            .setPositiveButton(localized("Delete","حذف")) { _,_ ->
                                runCatching { when(choice) { 4 -> store.clear(); 10 -> AdaptiveStore(this,2).clear(); else -> NeuralDataset(this).clear() } }
                                    .onFailure { toast(localized("Delete failed","تعذّر الحذف")) }
                            }.setNegativeButton(localized("Cancel","إلغاء"),null).show()
                    }
                }.setNegativeButton(localized("Cancel","إلغاء"),null).show()
        }
    }

    private fun bindViews() {
        txtOverlay       = findViewById(R.id.txtOverlayStatus)
        txtAccessibility = findViewById(R.id.txtAccessibilityStatus)
        txtStatus        = findViewById(R.id.txtStatus)
        txtEngineState   = findViewById(R.id.txtEngineState)
        txtResultRate    = findViewById(R.id.txtResultRate)
        txtFrameAge      = findViewById(R.id.txtFrameAge)
        txtProfile       = findViewById(R.id.txtProfile)
        calibrationView  = findViewById(R.id.calibrationView)
        rangeSummary     = findViewById(R.id.txtRangeSummary)
        calibrationStatus = findViewById(R.id.txtCalibrationStatus)
        detailStatus     = findViewById(R.id.txtCameraDetailStatus)
        widthSeek        = findViewById(R.id.seekRangeWidth)
        heightSeek       = findViewById(R.id.seekRangeHeight)
        centerXSeek      = findViewById(R.id.seekCenterX)
        centerYSeek      = findViewById(R.id.seekCenterY)
        distanceSwitch   = findViewById(R.id.switchDistanceDetail)
        safeSwitch       = findViewById(R.id.switchSafeCalibration)
        linkSwitch       = findViewById(R.id.switchLinkedRanges)
        handPicker       = findViewById(R.id.spinnerCalibrationHand)
        autoButton       = findViewById(R.id.btnAutoRange)
        btnOverlay       = findViewById(R.id.btnOverlay)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        btnStart         = findViewById(R.id.btnStart)
        btnRunBg         = findViewById(R.id.btnRunBackground)
        btnStop          = findViewById(R.id.btnStop)
        btnTestUp        = findViewById(R.id.btnTestUp)
        btnTestDown      = findViewById(R.id.btnTestDown)
        btnTestTap       = findViewById(R.id.btnTestTap)
    }

    private fun currentRange() = ControlRange(
        widthSeek.progress+10,heightSeek.progress+10,centerXSeek.progress,centerYSeek.progress
    )

    private fun renderRange() {
        val r=ranges.effective(selectedHand)
        val label=if(ranges.linked) localized("Shared (both hands)","مشترك لليدين") else if(selectedHand==0) localized("Left hand","اليد اليسرى") else localized("Right hand","اليد اليمنى")
        rangeSummary.text=localized("$label • X ${r.widthPercent}% • Y ${r.heightPercent}%\nCenter X ${r.horizontalCenter}% • Y ${r.verticalCenter}%","$label • X ${r.widthPercent}% • Y ${r.heightPercent}%\nالمركز X ${r.horizontalCenter}% • Y ${r.verticalCenter}%")
        calibrationView.setRanges(ranges,selectedHand)
    }
    private fun persistRanges() {
        CameraSettings.saveRanges(this,ranges)
        YvoraService.instance?.updateControlRanges(ranges)
        renderRange()
    }
    private fun restoreRange() {
        val r=ranges.effective(selectedHand)
        restoringRange=true
        widthSeek.progress=r.widthPercent-10;heightSeek.progress=r.heightPercent-10
        centerXSeek.progress=r.horizontalCenter;centerYSeek.progress=r.verticalCenter
        restoringRange=false
        renderRange()
    }
    private fun cancelCaptureUi() {
        YvoraService.instance?.cancelRangeCapture()
        capturing=false
        autoButton.text=localized("Start auto calibration","بدء المعايرة التلقائية")
    }

    private fun setupCalibration() {
        ranges=CameraSettings.readRanges(this)
        restoreRange()
        linkSwitch.isChecked=ranges.linked
        handPicker.adapter=android.widget.ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf(localized("Left hand (cyan)","اليسرى (سماوي)"),localized("Right hand (amber)","اليمنى (كهرماني)")))
        handPicker.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:android.view.View?,position:Int,id:Long) {
                if(selectedHand!=position) { cancelCaptureUi();selectedHand=position;restoreRange() }
            }
        }
        linkSwitch.setOnCheckedChangeListener { _,enabled ->
            if(!safeSwitch.isChecked) safeSwitch.isChecked=true
            cancelCaptureUi()
            ranges=ranges.link(enabled,selectedHand)
            persistRanges();restoreRange()
        }
        val listener=object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar:SeekBar?,progress:Int,fromUser:Boolean) {
                if(fromUser && !restoringRange) {
                    if(!safeSwitch.isChecked) safeSwitch.isChecked=true
                    cancelCaptureUi()
                    ranges=ranges.edit(selectedHand,currentRange())
                    persistRanges()
                }
            }
            override fun onStartTrackingTouch(seekBar:SeekBar?) { if(!safeSwitch.isChecked) safeSwitch.isChecked=true }
            override fun onStopTrackingTouch(seekBar:SeekBar?) {}
        }
        listOf(widthSeek,heightSeek,centerXSeek,centerYSeek).forEach { it.setOnSeekBarChangeListener(listener) }
        autoButton.setOnClickListener {
            val service=YvoraService.instance
            if(service==null) { toast(localized("Start the engine first","شغّل المحرك أولًا"));return@setOnClickListener }
            if(capturing) {
                val suggested=service.finishRangeCapture()
                cancelCaptureUi()
                if(suggested==null) {
                    toast(localized("Not enough reliable X/Y movement. Try again for 3–12 seconds.","الحركة الموثوقة غير كافية. حاول مجددًا لمدة 3–12 ثانية."))
                } else {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(localized("Apply measured range?","تطبيق النطاق المقاس؟"))
                        .setMessage(localized("X ${suggested.widthPercent}% • Y ${suggested.heightPercent}%\nCenter X ${suggested.horizontalCenter}% • Y ${suggested.verticalCenter}%","X ${suggested.widthPercent}% • Y ${suggested.heightPercent}%\nالمركز X ${suggested.horizontalCenter}% • Y ${suggested.verticalCenter}%"))
                        .setNegativeButton(localized("Cancel","إلغاء"),null)
                        .setPositiveButton(localized("Apply","تطبيق")) { _,_ ->
                            ranges=ranges.edit(selectedHand,suggested)
                            persistRanges();restoreRange()
                        }.show()
                }
            } else {
                safeSwitch.isChecked=true
                service.setCalibrationMode(true)
                if(service.beginRangeCapture(selectedHand)) {
                    capturing=true
                    autoButton.text=localized("Finish and review range","إنهاء ومراجعة النطاق")
                    calibrationStatus.text=localized("Move your selected open palm across comfortable left/right and up/down extremes, then finish.","حرّك الكف المفتوح المحدد إلى أقصى حدود مريحة أفقيًا وعموديًا، ثم أنهِ المعايرة.")
                } else toast(localized("Camera not ready or AI navigation active.","الكاميرا غير جاهزة أو التحكم الذكي نشط."))
            }
        }
        distanceSwitch.isChecked=CameraSettings.readDetail(this)==CameraDetail.DISTANCE
        distanceSwitch.setOnCheckedChangeListener { _,enabled ->
            CameraSettings.saveDetail(this,if(enabled) CameraDetail.DISTANCE else CameraDetail.AUTO)
            detailStatus.text=if(YvoraService.instance!=null) localized("Stop and restart engine to apply detail mode.","أوقف المحرك وأعد تشغيله لتطبيق وضع التفاصيل.") else localized("Applies at next engine start.","يُطبّق عند تشغيل المحرك مجددًا.")
        }
        safeSwitch.setOnCheckedChangeListener { _,enabled ->
            cancelCaptureUi()
            YvoraService.instance?.setCalibrationMode(enabled)
        }
        findViewById<Button>(R.id.btnResetCalibration).setOnClickListener {
            if(!safeSwitch.isChecked) safeSwitch.isChecked=true
            cancelCaptureUi()
            ranges=ranges.edit(selectedHand,ControlRange())
            persistRanges();restoreRange()
        }
    }

    private fun setupButtons() {
        btnOverlay.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivityForResult(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    ),
                    OVERLAY_CODE
                )
            }
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnStart.setOnClickListener {
            if (!hasCamera()) {
                toast(localized("Camera permission required","إذن الكاميرا مطلوب"))
                requestPermissions()
                return@setOnClickListener
            }
            if (!hasOverlay()) {
                toast(localized("Overlay permission required","إذن العرض فوق التطبيقات مطلوب"))
                return@setOnClickListener
            }

            // Check if already running
            if (YvoraService.instance != null) {
                toast(localized("⚡ Yvora is already running","Yvora يعمل بالفعل"))
                return@setOnClickListener
            }

            startYvora()
            txtEngineState.text = localized("Starting","جاري التشغيل")
            txtStatus.text = localized("Initializing hand tracking","تهيئة تتبع اليد")
        }

        btnRunBg.setOnClickListener {
            if (safeSwitch.isChecked) {
                toast(localized("Turn off safe calibration before running in background","أوقف المعايرة الآمنة قبل التشغيل في الخلفية"))
                return@setOnClickListener
            }
            if (!hasCamera()) {
                toast(localized("Camera permission required","إذن الكاميرا مطلوب"))
                requestPermissions()
                return@setOnClickListener
            }
            if (!hasOverlay()) {
                toast(localized("Overlay permission required","إذن العرض فوق التطبيقات مطلوب"))
                return@setOnClickListener
            }

            // Check if already running
            if (YvoraService.instance != null) {
                toast(localized("⚡ Already running — going to background","المحرك يعمل بالفعل — الانتقال للخلفية"))
                YvoraService.instance?.forceHidePointer()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(home)
                }, 300)
                return@setOnClickListener
            }

            YvoraService.instance?.forceHidePointer()
            startYvora()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                val home = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(home)
            }, 300)
            toast(localized("✅ Yvora running in background","Yvora يعمل في الخلفية"))
        }

        btnStop.setOnClickListener {
            // Check if running
            if (YvoraService.instance == null) {
                toast(localized("❌ Yvora is not running","Yvora لا يعمل"))
                return@setOnClickListener
            }

            YvoraService.instance?.forceHidePointer()
            stopYvora()
            txtEngineState.text = localized("Stopping","جاري الإيقاف")
            txtStatus.text = localized("Ending hand tracking","إنهاء تتبع اليد")
        }

        btnTestUp.setOnClickListener {
            val ok = YvoraAccessibilityService.performScroll("up")
            toast(if (ok) localized("✅ Scroll UP","تمرير لأعلى") else localized("❌ Enable accessibility first","فعّل إمكانية الوصول أولًا"))
        }

        btnTestDown.setOnClickListener {
            val ok = YvoraAccessibilityService.performScroll("down")
            toast(if (ok) localized("✅ Scroll DOWN","تمرير لأسفل") else localized("❌ Enable accessibility first","فعّل إمكانية الوصول أولًا"))
        }

        btnTestTap.setOnClickListener {
            val service = YvoraService.instance
            if (service != null) {
                val ok = YvoraAccessibilityService.performTap(
                    service.screenWidth / 2f,
                    service.screenHeight / 2f
                )
                toast(if (ok) localized("✅ Tap center","نقر المركز") else localized("❌ Enable accessibility first","فعّل إمكانية الوصول أولًا"))
            } else {
                toast(localized("Start Yvora first","شغّل Yvora أولًا"))
            }
        }
    }

    private fun startYvora() {
        val intent = Intent(this, YvoraService::class.java).apply {
            action = YvoraService.ACTION_START
            putExtra(YvoraService.EXTRA_CALIBRATION, safeSwitch.isChecked)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopYvora() {
        startService(Intent(this, YvoraService::class.java).apply {
            action = YvoraService.ACTION_STOP
        })
    }

    private fun requestPermissions() {
        val perms = mutableListOf(Manifest.permission.CAMERA).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this, needed.toTypedArray(), CAMERA_CODE
            )
        }
    }

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED

    private fun hasOverlay() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            Settings.canDrawOverlays(this)
        else true

    private fun updateStatuses() {
        val ov = hasOverlay()
        txtOverlay.text =
            if (ov) localized("Enabled","مفعّل") else localized("Not enabled","غير مفعّل")
        txtOverlay.setTextColor(
            if (ov) tint(R.color.accent_green) else tint(R.color.accent_orange)
        )
        btnOverlay.text = if (ov) localized("Settings","الإعدادات") else localized("Enable","تفعيل")

        val ac = YvoraAccessibilityService.isEnabled()
        txtAccessibility.text =
            if (ac) localized("Enabled","مفعّل") else localized("Not enabled","غير مفعّل")
        txtAccessibility.setTextColor(
            if (ac) tint(R.color.accent_green) else tint(R.color.accent_orange)
        )
        btnAccessibility.text = if (ac) localized("Settings","الإعدادات") else localized("Enable","تفعيل")

        val running = YvoraService.instance != null
        txtEngineState.text = if (running) localized("Engine running","المحرك يعمل") else localized("Standby","استعداد")
        txtEngineState.setTextColor(tint(R.color.accent))
        txtStatus.text = if (running) localized("Waiting for a tracking result","بانتظار نتيجة التتبع") else localized("Start to detect hand gestures.","شغّل المحرك للتعرف على إيماءات اليد.")
        txtStatus.setTextColor(tint(R.color.text_secondary))
        btnStart.text = if (running) localized("ENGINE\nACTIVE","المحرك\nنشط") else localized("START\nENGINE","تشغيل\nالمحرك")
        txtResultRate.text = "—"
        txtFrameAge.text = "—"
        txtProfile.text = localized("Adaptive pacing enabled","تنظيم معدل المعالجة التكيفي مفعّل")
        previousStatus = ""
        lastUiUpdate = -1000L
        lastSampleUpdate = -1000L
        if (!running) {
            calibrationView.setSamples(Float.NaN, Float.NaN, Float.NaN, Float.NaN, 0, 0)
            calibrationStatus.text = localized("Start engine to test your camera.","شغّل المحرك لاختبار الكاميرا.")
            detailStatus.text = localized("Applies at next engine start.","يُطبّق عند تشغيل المحرك مجددًا.")
        }

    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OVERLAY_CODE) updateStatuses()
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}