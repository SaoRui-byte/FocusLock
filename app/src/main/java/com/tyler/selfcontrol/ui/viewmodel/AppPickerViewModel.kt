package com.tyler.selfcontrol.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tyler.selfcontrol.domain.AppInfo
import com.tyler.selfcontrol.domain.ExpiryScheduler
import com.tyler.selfcontrol.domain.LockManager
import com.tyler.selfcontrol.domain.LockOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

data class InstalledAppUi(
    val packageName: String,
    val label: String
)

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lockManager: LockManager,
    private val expiryScheduler: ExpiryScheduler
) : ViewModel() {

    private val _apps = MutableStateFlow<List<InstalledAppUi>>(emptyList())
    val apps: StateFlow<List<InstalledAppUi>> = _apps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _lockedPackages = MutableStateFlow<Set<String>>(emptySet())
    val lockedPackages: StateFlow<Set<String>> = _lockedPackages.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _apps.value = loadLaunchableApps()
            _isLoading.value = false
        }
        viewModelScope.launch(Dispatchers.IO) {
            lockManager.observeLocks().collect { locks ->
                val now = lockManager.trustedNow()
                _lockedPackages.value = locks
                    .filter { it.unlockAt > now }
                    .map { it.packageName }
                    .toSet()
            }
        }
    }

    private fun loadLaunchableApps(): List<InstalledAppUi> {
        val packageManager = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = try {
            packageManager.queryIntentActivities(launcherIntent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        val collator = Collator.getInstance(Locale.CHINA)
        val comparator = Comparator<InstalledAppUi> { first, second ->
            collator.compare(first.label, second.label)
        }

        return resolveInfos
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                if (lockManager.isProtectedPackage(packageName)) return@mapNotNull null
                val label = info.loadLabel(packageManager).toString().ifBlank { packageName }
                InstalledAppUi(packageName = packageName, label = label)
            }
            .distinctBy { it.packageName }
            .sortedWith(comparator)
    }

    suspend fun lockSelected(apps: List<InstalledAppUi>, unlockAtMillis: Long): LockOutcome {
        val outcome = lockManager.lockApps(
            apps.map { AppInfo(it.packageName, it.label) },
            unlockAtMillis
        )
        expiryScheduler.reschedule()
        return outcome
    }

    fun nowTrusted(): Long = lockManager.trustedNow()
}
