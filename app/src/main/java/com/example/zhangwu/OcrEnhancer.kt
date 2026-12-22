package com.example.zhangwu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import java.util.UUID

/**
 * 新增：OCR 增强重识（Android 侧，配合 OcrPostProcessor 纯逻辑）。
 *
 * 两个病：
 *  1) 截图里 ¥129.00 常被认成 ¥12900 —— 把价格那一行裁出来放大 3 倍单独再认一次；
 *  2) 艺术字/描边字的商品名认成乱码 —— 先把整图做灰度+提对比度增强，再认一次，取好的那份。
 *
 * 全程本地（ML Kit 离线），不联网，不加依赖。
 */
object OcrEnhancer {

    /** 识别一张图，返回 (文本, 带文字内容的文字块)；失败返回 null。带文本供锚点法挑标题。 */
    fun recognize(context: Context, path: String): Pair<String, List<LabeledTextBox>>? {
        return try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            try {
                val result = Tasks.await(recognizer.process(image))
                val boxes = result.textBlocks.mapNotNull { block ->
                    block.boundingBox?.let { b ->
                        LabeledTextBox(TextBox(b.left, b.top, b.right, b.bottom), block.text)
                    }
                }
                result.text to boxes
            } finally {
                recognizer.close()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 新增：把价格行区域裁出来放大指定倍数另存，返回新图片路径；失败返回 null。
     * region 用原图坐标，这里按比例换算到降采样后的位图（和 cropAndSave 同一口径）。
     */
    fun cropUpscale(context: Context, sourcePath: String, region: TextBox, scale: Int = 3): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourcePath, bounds)
            val src = BitmapFactory.decodeFile(sourcePath) ?: return null
            try {
                val w = src.width
                val h = src.height
                val l = region.left.coerceIn(0, w - 1)
                val t = region.top.coerceIn(0, h - 1)
                val r = region.right.coerceIn(l + 1, w)
                val b = region.bottom.coerceIn(t + 1, h)
                val cropped = Bitmap.createBitmap(src, l, t, r - l, b - t)
                try {
                    val up = Bitmap.createScaledBitmap(cropped, (r - l) * scale, (b - t) * scale, true)
                    try {
                        saveJpeg(context, up)
                    } finally {
                        up.recycle()
                    }
                } finally {
                    cropped.recycle()
                }
            } finally {
                src.recycle()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 新增：整图灰度 + 对比度增强另存，返回新图片路径；失败返回 null。
     * 描边/艺术字提对比后 OCR 识别率明显回升。
     */
    fun enhanceContrast(context: Context, sourcePath: String): String? {
        return try {
            val src = BitmapFactory.decodeFile(sourcePath) ?: return null
            try {
                val gray = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(gray)
                val paint = Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                        setSaturation(0f)                       // 灰度
                        postConcat(ColorMatrix().apply {
                            // 提对比度 1.6 倍，亮度略降
                            set(floatArrayOf(
                                1.6f, 0f, 0f, 0f, -60f,
                                0f, 1.6f, 0f, 0f, -60f,
                                0f, 0f, 1.6f, 0f, -60f,
                                0f, 0f, 0f, 1f, 0f
                            ))
                        })
                    })
                }
                canvas.drawBitmap(src, 0f, 0f, paint)
                saveJpeg(context, gray)
            } finally {
                src.recycle()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun saveJpeg(context: Context, bitmap: Bitmap): String? {
        return try {
            val dir = File(context.filesDir, "images")
            if (!dir.exists() && !dir.mkdirs()) return null
            val out = File(dir, "ocr_${UUID.randomUUID()}.jpg")
            out.outputStream().use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)) return null
            }
            out.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
