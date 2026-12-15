package cz.fleetcore.app.crop

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.exifinterface.media.ExifInterface
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.FileOutputStream
import kotlin.math.abs

class CropActivity : ComponentActivity() {
    private lateinit var source: Uri
    private lateinit var output: Uri
    private lateinit var imageView: ImageView
    private lateinit var overlay: CropOverlayView
    private var bitmap: Bitmap? = null
    private var mode: String = MODE_VIN
    private var zoom = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val src = intent.getStringExtra(EXTRA_SOURCE)
        val out = intent.getStringExtra(EXTRA_OUTPUT)
        if (src.isNullOrBlank() || out.isNullOrBlank()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        source = Uri.parse(src)
        output = Uri.parse(out)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_VIN

        window.statusBarColor = Color.rgb(3, 63, 32)
        window.navigationBarColor = Color.BLACK

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }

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
        topBar.addView(ImageView(this).apply {
            setImageResource(android.R.drawable.ic_media_previous)
            setColorFilter(Color.WHITE)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))

        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(TextView(this).apply {
            text = "Upravit ořez"
            setTextColor(Color.WHITE)
            textSize = 18f
        })
        titleBox.addView(TextView(this).apply {
            text = if (mode == MODE_VIN) "Upravte výřez oblasti s VIN" else "Upravte ořez fotografie"
            setTextColor(0xFFD7E8DE.toInt())
            textSize = 12f
        })
        topBar.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(topBar, LinearLayout.LayoutParams(-1, -2))

        val frame = FrameLayout(this)
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.MATRIX
            setBackgroundColor(Color.BLACK)
        }
        overlay = CropOverlayView(this, mode == MODE_VIN)
        frame.addView(imageView, FrameLayout.LayoutParams(-1, -1))
        frame.addView(overlay, FrameLayout.LayoutParams(-1, -1))

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(8))
            setBackgroundColor(0xFF080808.toInt())
        }
        tools.addView(toolButton("Otočit", android.R.drawable.ic_menu_rotate) { rotate90() }, LinearLayout.LayoutParams(0, dp(70), 1f))
        tools.addView(toolButton("Přiblížit", android.R.drawable.ic_menu_zoom) { toggleZoom() }, LinearLayout.LayoutParams(0, dp(70), 1f))
        tools.addView(toolButton("Automaticky", android.R.drawable.ic_menu_crop) { resetCrop() }, LinearLayout.LayoutParams(0, dp(70), 1f))
        root.addView(tools, LinearLayout.LayoutParams(-1, -2))

        val confirm = TextView(this).apply {
            text = "Potvrdit ořez"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(0xFF0B9340.toInt(), dp(10).toFloat())
            setOnClickListener { saveCrop() }
        }
        root.addView(confirm, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(14)
            rightMargin = dp(14)
            bottomMargin = dp(14)
        })

        setContentView(root)

        bitmap = loadBitmapWithOrientation(source)
        if (bitmap == null) {
            Toast.makeText(this, "Fotografii se nepodařilo načíst.", Toast.LENGTH_LONG).show()
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        imageView.setImageBitmap(bitmap)
        imageView.post {
            updateImageMatrix()
            resetCrop()
        }
    }

    private fun loadBitmapWithOrientation(uri: Uri): Bitmap? {
        val original = contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream) ?: return null
        val orientation = try {
            contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return original
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
    }

    private fun updateImageMatrix() {
        val bmp = bitmap ?: return
        if (imageView.width <= 0 || imageView.height <= 0) return

        val fitScale = minOf(
            imageView.width.toFloat() / bmp.width.toFloat(),
            imageView.height.toFloat() / bmp.height.toFloat()
        )
        val scale = fitScale * zoom
        val dx = (imageView.width - bmp.width * scale) / 2f
        val dy = (imageView.height - bmp.height * scale) / 2f
        val m = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        imageView.imageMatrix = m
    }

    private fun rotate90() {
        val bmp = bitmap ?: return
        val matrix = Matrix().apply { postRotate(90f) }
        bitmap = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        zoom = 1f
        imageView.setImageBitmap(bitmap)
        imageView.post {
            updateImageMatrix()
            resetCrop()
        }
    }

    private fun toggleZoom() {
        zoom = when {
            zoom < 1.2f -> 1.35f
            zoom < 1.6f -> 1.75f
            else -> 1f
        }
        updateImageMatrix()
    }

    private fun resetCrop() {
        overlay.resetDefault()
    }

    private fun saveCrop() {
        val bmp = bitmap ?: return
        val inverse = Matrix()
        if (!imageView.imageMatrix.invert(inverse)) {
            Toast.makeText(this, "Výřez se nepodařilo vypočítat.", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedInView = RectF(overlay.cropRect)
        val imageBoundsInView = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat()).also {
            imageView.imageMatrix.mapRect(it)
        }
        if (!selectedInView.intersect(imageBoundsInView)) {
            Toast.makeText(this, "Výřez musí být nad fotografií.", Toast.LENGTH_LONG).show()
            return
        }

        val selectedInBitmap = RectF(selectedInView)
        inverse.mapRect(selectedInBitmap)
        val x1 = selectedInBitmap.left.toInt().coerceIn(0, bmp.width - 1)
        val y1 = selectedInBitmap.top.toInt().coerceIn(0, bmp.height - 1)
        val x2 = selectedInBitmap.right.toInt().coerceIn(x1 + 1, bmp.width)
        val y2 = selectedInBitmap.bottom.toInt().coerceIn(y1 + 1, bmp.height)
        val cropped = Bitmap.createBitmap(bmp, x1, y1, x2 - x1, y2 - y1)

        try {
            contentResolver.openFileDescriptor(output, "w")?.use { pfd ->
                FileOutputStream(pfd.fileDescriptor).use { stream ->
                    cropped.compress(Bitmap.CompressFormat.JPEG, 96, stream)
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Výřez se nepodařilo uložit: ${e.message}", Toast.LENGTH_LONG).show()
            return
        }

        intent.putExtra(EXTRA_OUTPUT, output.toString())
        setResult(Activity.RESULT_OK, intent)
        finish()
    }

    private fun toolButton(label: String, iconRes: Int, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            addView(ImageView(this@CropActivity).apply {
                setImageResource(iconRes)
                setColorFilter(Color.WHITE)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = rounded(0xFF252525.toInt(), dp(28).toFloat())
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(TextView(this@CropActivity).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 11f
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_SOURCE = "source_uri"
        const val EXTRA_OUTPUT = "output_uri"
        const val EXTRA_MODE = "crop_mode"
        const val MODE_VIN = "vin"
        const val MODE_VEHICLE = "vehicle"
    }
}

private class CropOverlayView(
    context: android.content.Context,
    private val vinMode: Boolean
) : View(context) {
    val cropRect = RectF()

    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * resources.displayMetrics.density
        color = Color.WHITE
    }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * resources.displayMetrics.density
        color = 0x88FFFFFF.toInt()
    }
    private val shade = Paint().apply {
        style = Paint.Style.FILL
        color = 0x99000000.toInt()
    }

    private var initialized = false
    private var lastX = 0f
    private var lastY = 0f
    private var mode = Mode.NONE

    private val handleRadius = 8f * resources.displayMetrics.density
    private val hitRadius = 46f * resources.displayMetrics.density
    private val minW = 110f * resources.displayMetrics.density
    private val minH = (if (vinMode) 28f else 65f) * resources.displayMetrics.density

    private enum class Mode { NONE, MOVE, TL, TR, BL, BR }

    fun resetDefault() {
        if (width <= 0 || height <= 0) return
        if (vinMode) {
            cropRect.set(width * .07f, height * .44f, width * .93f, height * .56f)
        } else {
            cropRect.set(width * .07f, height * .15f, width * .93f, height * .83f)
        }
        initialized = true
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!initialized && width > 0 && height > 0) resetDefault()

        canvas.drawRect(0f, 0f, width.toFloat(), cropRect.top, shade)
        canvas.drawRect(0f, cropRect.bottom, width.toFloat(), height.toFloat(), shade)
        canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, shade)
        canvas.drawRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom, shade)

        canvas.drawRect(cropRect, border)
        val x1 = cropRect.left + cropRect.width() / 3f
        val x2 = cropRect.left + cropRect.width() * 2f / 3f
        val y1 = cropRect.top + cropRect.height() / 3f
        val y2 = cropRect.top + cropRect.height() * 2f / 3f
        canvas.drawLine(x1, cropRect.top, x1, cropRect.bottom, grid)
        canvas.drawLine(x2, cropRect.top, x2, cropRect.bottom, grid)
        canvas.drawLine(cropRect.left, y1, cropRect.right, y1, grid)
        canvas.drawLine(cropRect.left, y2, cropRect.right, y2, grid)

        canvas.drawCircle(cropRect.left, cropRect.top, handleRadius, handle)
        canvas.drawCircle(cropRect.right, cropRect.top, handleRadius, handle)
        canvas.drawCircle(cropRect.left, cropRect.bottom, handleRadius, handle)
        canvas.drawCircle(cropRect.right, cropRect.bottom, handleRadius, handle)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x
                lastY = e.y
                mode = hit(e.x, e.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    Mode.MOVE -> move(e.x - lastX, e.y - lastY)
                    Mode.TL -> resize(left = e.x, top = e.y)
                    Mode.TR -> resize(right = e.x, top = e.y)
                    Mode.BL -> resize(left = e.x, bottom = e.y)
                    Mode.BR -> resize(right = e.x, bottom = e.y)
                    Mode.NONE -> Unit
                }
                lastX = e.x
                lastY = e.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mode = Mode.NONE
                return true
            }
        }
        return true
    }

    private fun hit(x: Float, y: Float): Mode {
        fun near(px: Float, py: Float): Boolean = abs(x - px) <= hitRadius && abs(y - py) <= hitRadius
        return when {
            near(cropRect.left, cropRect.top) -> Mode.TL
            near(cropRect.right, cropRect.top) -> Mode.TR
            near(cropRect.left, cropRect.bottom) -> Mode.BL
            near(cropRect.right, cropRect.bottom) -> Mode.BR
            cropRect.contains(x, y) -> Mode.MOVE
            else -> Mode.NONE
        }
    }

    private fun move(dx: Float, dy: Float) {
        cropRect.offset(dx, dy)
        if (cropRect.left < 0) cropRect.offset(-cropRect.left, 0f)
        if (cropRect.top < 0) cropRect.offset(0f, -cropRect.top)
        if (cropRect.right > width) cropRect.offset(width - cropRect.right, 0f)
        if (cropRect.bottom > height) cropRect.offset(0f, height - cropRect.bottom)
    }

    private fun resize(left: Float? = null, top: Float? = null, right: Float? = null, bottom: Float? = null) {
        left?.let { cropRect.left = it.coerceIn(0f, cropRect.right - minW) }
        right?.let { cropRect.right = it.coerceIn(cropRect.left + minW, width.toFloat()) }
        top?.let { cropRect.top = it.coerceIn(0f, cropRect.bottom - minH) }
        bottom?.let { cropRect.bottom = it.coerceIn(cropRect.top + minH, height.toFloat()) }
    }
}
