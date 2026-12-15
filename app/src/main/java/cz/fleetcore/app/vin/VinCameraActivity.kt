package cz.fleetcore.app.vin

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.FileProvider
import cz.fleetcore.app.crop.CropActivity
import java.io.File

class VinCameraActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var torchEnabled = false

    private val cropLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val output = result.data
                ?.getStringExtra(CropActivity.EXTRA_OUTPUT)
                ?.let(Uri::parse)

            if (output != null) {
                setResult(
                    Activity.RESULT_OK,
                    Intent().putExtra(EXTRA_CROPPED_URI, output.toString())
                )
                finish()
            }
        }
    }

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) launchCrop(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(3, 63, 32)
        window.navigationBarColor = Color.BLACK

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))

        root.addView(VinGuideView(this), FrameLayout.LayoutParams(-1, -1))

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setBackgroundColor(Color.rgb(3, 76, 39))
        }
        ViewCompat.setOnApplyWindowInsetsListener(topBar) { view, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            view.setPadding(dp(8), status.top + dp(10), dp(8), dp(10))
            insets
        }
        val back = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_media_previous)
            setColorFilter(Color.WHITE)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }
        topBar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))

        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(TextView(this).apply {
            text = "VIN fotoaparát"
            setTextColor(Color.WHITE)
            textSize = 18f
        })
        titleBox.addView(TextView(this).apply {
            text = "Nasaďte VIN do rámečku"
            setTextColor(0xFFD7E8DE.toInt())
            textSize = 12f
        })
        topBar.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))

        val flashTop = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_lock_idle_charging)
            setColorFilter(Color.WHITE)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { toggleTorch() }
        }
        topBar.addView(flashTop, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(topBar, FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.TOP })

        val guideHint = TextView(this).apply {
            text = "✓  Umístěte VIN do rámečku a zaostřete"
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = rounded(0xAA202020.toInt(), dp(18).toFloat())
        }
        root.addView(guideHint, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(116)
        })

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0xD9000000.toInt())
            )
        }

        controls.addView(controlButton("Galerie", android.R.drawable.ic_menu_gallery, false) {
            galleryLauncher.launch("image/*")
        }, LinearLayout.LayoutParams(0, dp(92), 1f))

        controls.addView(controlButton("Snímat", android.R.drawable.ic_menu_camera, true) { view ->
            view.isEnabled = false
            takePhoto { view.isEnabled = true }
        }, LinearLayout.LayoutParams(0, dp(92), 1f))

        controls.addView(controlButton("Světlo", android.R.drawable.ic_lock_idle_charging, false) {
            toggleTorch()
        }, LinearLayout.LayoutParams(0, dp(92), 1f))

        root.addView(controls, FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.BOTTOM })

        setContentView(root)
        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val cameraProvider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                Toast.makeText(this, "Fotoaparát se nepodařilo spustit: ${e.message ?: "neznámá chyba"}", Toast.LENGTH_LONG).show()
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun toggleTorch() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) {
            Toast.makeText(this, "Zařízení nemá dostupné LED světlo.", Toast.LENGTH_SHORT).show()
            return
        }
        torchEnabled = !torchEnabled
        cam.cameraControl.enableTorch(torchEnabled)
    }

    private fun takePhoto(done: () -> Unit) {
        val capture = imageCapture ?: run { done(); return }
        val dir = File(cacheDir, "vin_images").apply { mkdirs() }
        val file = File(dir, "vin_source_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    val uri = FileProvider.getUriForFile(
                        this@VinCameraActivity,
                        "${packageName}.fileprovider",
                        file
                    )
                    launchCrop(uri)
                    done()
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(this@VinCameraActivity, "Fotografii se nepodařilo pořídit.", Toast.LENGTH_SHORT).show()
                    done()
                }
            }
        )
    }

    private fun launchCrop(source: Uri) {
        val dir = File(cacheDir, "vin_images").apply { mkdirs() }
        val outFile = File(dir, "vin_crop_${System.currentTimeMillis()}.jpg")
        val outUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", outFile)

        cropLauncher.launch(
            Intent(this, CropActivity::class.java).apply {
                putExtra(CropActivity.EXTRA_SOURCE, source.toString())
                putExtra(CropActivity.EXTRA_OUTPUT, outUri.toString())
                putExtra(CropActivity.EXTRA_MODE, CropActivity.MODE_VIN)
            }
        )
    }

    private fun controlButton(
        label: String,
        iconRes: Int,
        primary: Boolean,
        onClick: (View) -> Unit
    ): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick(it) }
        }
        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            setPadding(dp(if (primary) 15 else 13), dp(if (primary) 15 else 13), dp(if (primary) 15 else 13), dp(if (primary) 15 else 13))
            background = rounded(if (primary) 0xFF0B9B43.toInt() else 0xCC252525.toInt(), dp(40).toFloat())
        }
        wrap.addView(icon, LinearLayout.LayoutParams(dp(if (primary) 68 else 56), dp(if (primary) 68 else 56)))
        wrap.addView(TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        })
        return wrap
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_CROPPED_URI = "cropped_vin_uri"
    }
}

private class VinGuideView(context: android.content.Context) : View(context) {
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF21B24B.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4f * resources.displayMetrics.density
    }
    private val shade = Paint().apply { color = 0x33000000 }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val rect = RectF(w * .08f, h * .35f, w * .92f, h * .58f)
        canvas.drawRect(0f, 0f, w, rect.top, shade)
        canvas.drawRect(0f, rect.bottom, w, h, shade)
        canvas.drawRect(0f, rect.top, rect.left, rect.bottom, shade)
        canvas.drawRect(rect.right, rect.top, w, rect.bottom, shade)
        canvas.drawRoundRect(rect, 10f, 10f, border)
    }
}
