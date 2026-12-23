package com.tyler.selfcontrol.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tyler.selfcontrol.data.model.LockedApp
import com.tyler.selfcontrol.domain.ExpiryScheduler
import com.tyler.selfcontrol.domain.LockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val lockManager: LockManager,
    private val expiryScheduler: ExpiryScheduler
) : ViewModel() {

    val lockedApps: StateFlow<List<LockedApp>> = lockManager.observeLocks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isDeviceOwner = MutableStateFlow(lockManager.isDeviceOwner())
    val isDeviceOwner: StateFlow<Boolean> = _isDeviceOwner.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            lockManager.processExpiredLocks()
            expiryScheduler.reschedule()
            _isDeviceOwner.value = lockManager.isDeviceOwner()
        }
    }

    fun nowTrusted(): Long = lockManager.trustedNow()
}
