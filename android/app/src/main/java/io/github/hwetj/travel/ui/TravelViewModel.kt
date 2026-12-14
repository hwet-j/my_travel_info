package io.github.hwetj.travel.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.hwetj.travel.data.RefreshResult
import io.github.hwetj.travel.data.Repository
import io.github.hwetj.travel.data.TravelData
import kotlinx.coroutines.launch

class TravelViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    var data by mutableStateOf<TravelData?>(null); private set
    var refreshing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var stars by mutableStateOf(repo.stars()); private set
    var lastChecked by mutableStateOf(repo.lastChecked()); private set
    var loadError by mutableStateOf<String?>(null); private set

    init {
        viewModelScope.launch {
            runCatching { repo.loadLocal() }
                .onSuccess { data = it }
                .onFailure { loadError = it.message }
            refresh(silent = true)
        }
    }

    fun refresh(silent: Boolean = false) {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            val (result, newData) = repo.refresh(data)
            if (newData != null) data = newData
            lastChecked = repo.lastChecked()
            refreshing = false
            message = when (result) {
                RefreshResult.Updated -> "최신 여행 정보로 업데이트했어요"
                RefreshResult.UpToDate -> if (silent) null else "이미 최신 정보예요"
                is RefreshResult.Failed -> if (silent) null else "업데이트하지 못했어요. 저장된 정보를 보여 드려요"
            }
        }
    }

    fun consumeMessage() { message = null }

    fun toggleStar(key: String) {
        stars = if (key in stars) stars - key else stars + key
        repo.setStars(stars)
    }
}
