package com.example.zhangwu.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.database.AssetRepository
import com.example.zhangwu.ImageCompressor
import com.example.zhangwu.model.Asset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AssetViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: AssetRepository

    init {
        val assetDao = AppDatabase.getDatabase(application).assetDao()
        repository = AssetRepository(assetDao)
    }

    val allAssets: Flow<List<Asset>> = repository.getAllAssets()

    fun insertAsset(asset: Asset) = viewModelScope.launch {
        repository.insertAsset(asset)
    }

    fun updateAsset(asset: Asset) = viewModelScope.launch {
        repository.updateAsset(asset)
    }

    fun deleteAsset(asset: Asset) = viewModelScope.launch {
        repository.deleteAsset(asset)
    }

    /**
     * 批量恢复资产（用于从备份恢复）：事务化先清空再插入，失败回滚保证零丢失
     */
    fun restoreAllAssets(assets: List<Asset>) = viewModelScope.launch {
        repository.replaceAll(assets)
    }

    /**
     * 修复：把历史只存了 content:// 临时地址的资产图片尝试压缩落盘并回写。
     * 读不到相册原图（授权已失效）时保持原值不动，不影响现有数据。
     */
    fun repairLegacyImages() = viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<android.app.Application>()
        for (asset in repository.getAllAssets().first()) {
            val uri = asset.imageUri ?: continue
            if (!ImageCompressor.needsMigration(uri)) continue
            val migrated = ImageCompressor.migrateAsync(app, uri)
            if (migrated != null) repository.updateAsset(asset.copy(imageUri = migrated))
        }
    }
}
