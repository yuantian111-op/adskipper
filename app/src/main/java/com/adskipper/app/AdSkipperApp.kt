package com.adskipper.app

import android.app.Application
import com.adskipper.app.data.repository.AdSkipRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AdSkipperApp : Application() {

    private val applicationScope = CoroutineScope(
        SupervisorJob() +
            Dispatchers.Default +
            CoroutineExceptionHandler { _, _ -> }
    )

    private lateinit var repository: AdSkipRepository

    override fun onCreate() {
        super.onCreate()

        repository = AdSkipRepository(
            context = applicationContext,
            applicationScope = applicationScope
        )

        // 仓库完成构造后再发布，避免其他组件读取未初始化的依赖。
        instance = this

        applicationScope.launch {
            repository.ensureSeedData()
        }

        applicationScope.launch {
            repository.pruneOldLogs(retentionDays = 30L)
        }
    }

    companion object {

        @Volatile
        private var instance: AdSkipperApp? = null

        fun repositoryOrNull(): AdSkipRepository? {
            return instance?.repository
        }

        fun requireRepository(): AdSkipRepository {
            return checkNotNull(repositoryOrNull()) {
                "瞬跳应用仓库尚未初始化"
            }
        }

        fun launchBackground(
            block: suspend CoroutineScope.() -> Unit
        ) {
            val app = instance ?: return

            app.applicationScope.launch(
                block = block
            )
        }
    }
}
