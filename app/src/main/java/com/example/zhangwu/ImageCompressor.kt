package com.example.zhangwu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.zhangwu.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

/**
 * 图片瘦身器：把用户选的任意大图压成缩略图再落盘（只存小图，不存原图）。
 *
 * 卡片显示区实际只需要 ~330px（120dp @ 2.75x），这里统一压到最长边 720px、
 * JPEG 质量 70：一张 4000x3000、3~5MB 的手机照片 → 约 80~120KB，缩小约 40 倍，
 * 解码和渲染都轻一个数量级，老机器滑动也能跑满帧。
 *
 * 规则：
 *  - 新增/换图时调用 [compress]：读原图 → 降采样到缩略尺寸 → JPEG 写入 filesDir/images/thumb_*。
 *  - 已是本应用缩略图（thumb_ 前缀且文件存在）不再重复压缩，避免二次损伤。
 *  - 失败时打状态日志并返回 null，调用方必须提示用户，绝不能把 content:// 临时地址存库。
 */
object ImageCompressor {

    private const val TAG = "ImageCompressor"

    /** 缩略图最长边像素 */
    private const val MAX_DIM = 720

    /** JPEG 压缩质量（0-100），70 在体积/清晰度之间平衡 */
    private const val QUALITY = 70

    /** 缩略图文件名前缀，用于识别本应用已压缩的小图 */
    private const val THUMB_PREFIX = "thumb_"

    /**
     * 把 [sourceUri] 指向的图片压缩成缩略图并写入私有目录。
     * @return 压缩后的 file:// Uri；压缩失败返回 null（调用方保留原值并提示用户）。
     */
    fun compress(context: Context, sourceUri: Uri): Uri? {
        return try {
            val resolver = context.contentResolver

            // 修复：Photo Picker 的 content:// 流在部分机型上不支持 mark/reset，
            // 直接交给 BitmapFactory.decodeStream 会因 reset 失败而静默返回 null，
            // 导致上层把临时 content:// 存进数据库（备份恢复全部丢图）。
            // 一次性读成字节数组，后续取尺寸、解码、读 EXIF 都从同一份字节走，彻底绕开流限制。
            val bytes = resolver.openInputStream(sourceUri)?.use { it.readBytes() } ?: return null
            if (bytes.isEmpty()) {
                AppLog.w(TAG, "compress failed: empty input")
                return null
            }

            // 1. 先只读尺寸（inJustDecodeBounds 不解码像素，几乎零开销）
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                AppLog.w(TAG, "compress failed: decode bounds")
                return null
            }

            // 2. 按 2 的幂降采样，让解码内存和像素量立刻降下来（避免大图 OOM）
            var sample = 1
            while (bounds.outWidth / sample > MAX_DIM || bounds.outHeight / sample > MAX_DIM) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: run {
                AppLog.w(TAG, "compress failed: decode bitmap")
                return null
            }

            // 3. 精确缩放到最长边 MAX_DIM（inSampleSize 是 2 的幂，可能压过头，补一次精确缩放）
            val scaled = if (src.width <= MAX_DIM && src.height <= MAX_DIM) {
                src
            } else {
                val w = if (src.width >= src.height) MAX_DIM else (src.width * MAX_DIM / src.height)
                val h = if (src.height >= src.width) MAX_DIM else (src.height * MAX_DIM / src.width)
                val resized = Bitmap.createScaledBitmap(src, w, h, true)
                if (resized !== src) src.recycle()
                resized
            }

            // 4. 校正 EXIF 方向（手机照片竖拍时像素是横的，靠 EXIF 转向；压缩会丢 EXIF，必须先转正）
            val rotated = applyExifRotation(bytes, scaled)
            if (rotated !== scaled) scaled.recycle()

            // 5. JPEG 写入私有目录（杜绝透明通道变黑底，照片场景 JPEG 最省）
            val dir = File(context.filesDir, "images").apply { mkdirs() }
            val out = File(dir, "$THUMB_PREFIX${UUID.randomUUID()}.jpg")
            out.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            rotated.recycle()
            Uri.fromFile(out)
        } catch (e: Exception) {
            // 日志只打异常类型，不打 URI、路径或图片内容
            AppLog.w(TAG, "compress failed: ${e.javaClass.simpleName}")
            null
        }
    }

    /**
     * 异步版压缩：IO 线程解码写盘（大图压缩几十毫秒~上百毫秒，别卡主线程）。
     * 调用方从协程里 suspend 调用，返回压缩后的 file:// Uri；失败返回 null（调用方提示用户）。
     */
    suspend fun compressAsync(context: Context, sourceUri: Uri): Uri? =
        withContext(Dispatchers.IO) { compress(context, sourceUri) }

    /** 读取 EXIF 方向并旋转位图；无方向信息原样返回 */
    private fun applyExifRotation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        return try {
            val rotation = ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ).let {
                when (it) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
            if (rotation == 0f) {
                bitmap
            } else {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "exif rotation skipped: ${e.javaClass.simpleName}")
            bitmap
        }
    }

    /**
     * 判断 [uri] 是否已是本应用生成的缩略图（file:// 且落在 files/images/thumb_* 且文件存在）。
     * 老资产的死路径、content:// 分享链接一律视为"待压缩的原图源"。
     */
    fun isAlreadyThumb(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val imagesDir = File(context.filesDir, "images").absolutePath
        return path.startsWith("$imagesDir${File.separator}$THUMB_PREFIX") && File(path).exists()
    }

    /**
     * 该 [uri] 现在还能不能加载（列表卡片在渲染前先问一嘴）：
     *  - file:// 路径：文件不存在 = 死路径（老数据的图已丢），返回 false，卡片回落成图标，省一次失败 IO
     *  - 其它 scheme（content:// 等）：无法低成本求证，一律视为可加载
     */
    fun isLoadable(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return true
        val path = uri.path ?: return false
        return File(path).exists()
    }

    /** 该字符串是否为不可迁移的临时/外部图片地址，需要落盘迁移 */
    fun needsMigration(uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        return uri.startsWith("content://") || uri.startsWith("http://") || uri.startsWith("https://")
    }

    /** 迁移单条临时地址：成功返回新的 file:// 字符串，失败返回 null（调用方保留原值） */
    suspend fun migrateAsync(context: Context, uri: String?): String? {
        if (!needsMigration(uri)) return null
        return compressAsync(context, Uri.parse(uri))?.toString()
    }
}
