package com.example.restredder.ui.packages

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.restredder.R
import com.example.restredder.data.photo.PhotoEncoder
import com.example.restredder.data.photo.PhotoTooLargeException
import com.example.restredder.data.repository.BagOffer
import com.example.restredder.data.repository.BagRepository
import com.example.restredder.data.repository.BagUnavailableException
import com.example.restredder.data.repository.QuantityBelowReservationsException
import com.example.restredder.data.repository.StoreUnavailableException
import com.example.restredder.data.model.Bag
import com.example.restredder.ui.components.PhotoPickerCallbacks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BagForm(
    val title: String = "",
    val description: String = "",
    val price: String = "",
    val originalValue: String = "",
    val quantity: String = "",
    val pickupStart: Int? = null,
    val pickupEnd: Int? = null
)

data class CreateBagUiState(
    val isLoading: Boolean = false,
    val existingBag: Bag? = null,
    val isPublishing: Boolean = false,
    val isPublished: Boolean = false,
    val photoBase64: String = "",
    val isProcessingPhoto: Boolean = false,
    @get:StringRes val photoErrorRes: Int? = null,
    // True when a photo permission can only be turned on in the app settings.
    val showOpenSettings: Boolean = false,
    @get:StringRes val errorRes: Int? = null
)

// AndroidViewModel: reading the photo needs the app context.
class CreateBagViewModel(application: Application, savedStateHandle: SavedStateHandle) :
    AndroidViewModel(application), PhotoPickerCallbacks {
    private val storeId: String = checkNotNull(savedStateHandle[STORE_ID])
    private val bagId: String? = savedStateHandle[BAG_ID]
    val isEditing = bagId != null
    private val repository = BagRepository()
    private val photoEncoder = PhotoEncoder(application)
    private var photoJob: Job? = null
    private val _uiState = MutableStateFlow(CreateBagUiState(isLoading = isEditing))
    val uiState = _uiState.asStateFlow()

    init {
        if (bagId != null) {
            viewModelScope.launch {
                try {
                    val bag = repository.getBagForEdit(storeId, bagId)
                    _uiState.value = CreateBagUiState(existingBag = bag, photoBase64 = bag.photoBase64)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.value = CreateBagUiState(errorRes = R.string.bag_error_load)
                }
            }
        }
    }

    override fun createCameraUri(): Uri = photoEncoder.createCameraUri()

    override fun onPhotoPicked(uri: Uri) {
        if (_uiState.value.isPublishing) return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessingPhoto = true,
                    photoErrorRes = null,
                    errorRes = null,
                    showOpenSettings = false
                )
            }

            photoEncoder.encode(uri).fold(
                onSuccess = { base64 ->
                    _uiState.update { it.copy(photoBase64 = base64, isProcessingPhoto = false) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isProcessingPhoto = false,
                            photoErrorRes = if (error is PhotoTooLargeException) {
                                R.string.error_photo_too_large
                            } else {
                                R.string.error_photo_failed
                            }
                        )
                    }
                }
            )
        }
    }

    override fun onPhotoPermissionDenied(isCamera: Boolean) {
        if (_uiState.value.isPublishing) return
        _uiState.update {
            it.copy(
                photoErrorRes = if (isCamera) {
                    R.string.error_camera_permission_denied
                } else {
                    R.string.error_gallery_permission_denied
                },
                showOpenSettings = false
            )
        }
    }

    override fun onPhotoPermissionBlocked(isCamera: Boolean) {
        if (_uiState.value.isPublishing) return
        _uiState.update {
            it.copy(
                photoErrorRes = if (isCamera) {
                    R.string.camera_permission_settings
                } else {
                    R.string.gallery_permission_settings
                },
                showOpenSettings = true
            )
        }
    }

    override fun onCameraUnavailable() {
        if (_uiState.value.isPublishing) return
        _uiState.update { it.copy(photoErrorRes = R.string.error_no_camera, showOpenSettings = false) }
    }

    fun removePhoto() {
        if (_uiState.value.isPublishing) return
        photoJob?.cancel()
        _uiState.update {
            it.copy(
                photoBase64 = "",
                isProcessingPhoto = false,
                photoErrorRes = null,
                showOpenSettings = false
            )
        }
    }

    fun publish(form: BagForm) {
        val state = _uiState.value
        if (state.isPublishing || state.isPublished || state.isProcessingPhoto ||
            (isEditing && state.existingBag == null)
        ) return

        val price = parsePrice(form.price)
        val originalValue = parsePrice(form.originalValue)
        val quantity = form.quantity.trim().toIntOrNull()
        val today = Calendar.getInstance()
        val existing = state.existingBag
        val keepPickupWindow = existing != null &&
            form.pickupStart == existing.pickupStart?.toDate()?.let { minutesOnDate(it, today) } &&
            form.pickupEnd == existing.pickupEnd?.toDate()?.let { minutesOnDate(it, today) }
        val start = if (keepPickupWindow) existing?.pickupStart?.toDate()
            else pickupTimeToday(form.pickupStart, today)
        val end = if (keepPickupWindow) existing?.pickupEnd?.toDate()
            else pickupTimeToday(form.pickupEnd, today)

        val error = when {
            state.photoBase64.isBlank() -> R.string.bag_error_photo
            form.title.isBlank() || form.description.isBlank() -> R.string.bag_error_required
            price == null || originalValue == null || price > originalValue -> R.string.bag_error_price
            quantity == null || quantity <= 0 -> R.string.bag_error_quantity
            start == null || end == null || !end.after(start) ||
                (!keepPickupWindow && !end.after(today.time)) ->
                R.string.bag_error_pickup
            else -> null
        }
        if (error != null) {
            _uiState.value = state.copy(errorRes = error)
            return
        }

        val offer = BagOffer(
            title = form.title.trim(),
            description = form.description.trim(),
            price = checkNotNull(price),
            originalValue = checkNotNull(originalValue),
            quantity = checkNotNull(quantity),
            pickupStart = Timestamp(checkNotNull(start)),
            pickupEnd = Timestamp(checkNotNull(end)),
            photoBase64 = state.photoBase64
        )

        _uiState.value = state.copy(isPublishing = true, errorRes = null)
        viewModelScope.launch {
            try {
                if (bagId == null) repository.publish(storeId, offer)
                else repository.update(storeId, bagId, offer)
                _uiState.value = state.copy(isPublished = true, errorRes = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorRes = when {
                    e is StoreUnavailableException -> R.string.bag_error_store
                    e is BagUnavailableException -> R.string.bag_error_load
                    e is QuantityBelowReservationsException -> R.string.bag_error_reserved_quantity
                    e is FirebaseFirestoreException -> when (e.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            R.string.bag_error_permission
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            R.string.error_network
                        else -> R.string.bag_error_publish
                    }
                    else -> R.string.bag_error_publish
                }
                _uiState.value = state.copy(errorRes = errorRes)
            }
        }
    }

    private fun parsePrice(input: String): Double? {
        val value = input.trim()
        if (!PRICE_PATTERN.matches(value)) return null
        return value.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    }

    companion object {
        const val STORE_ID = "storeId"
        const val BAG_ID = "bagId"
        private val PRICE_PATTERN = Regex("[0-9]+([.,][0-9]{1,2})?")
    }
}

internal const val MINUTES_PER_HOUR = 60

internal fun minutesOnDate(date: Date, day: Calendar = Calendar.getInstance()): Int? {
    val pickup = (day.clone() as Calendar).apply { time = date }
    if (pickup.get(Calendar.YEAR) != day.get(Calendar.YEAR) ||
        pickup.get(Calendar.DAY_OF_YEAR) != day.get(Calendar.DAY_OF_YEAR)
    ) return null
    return pickup.get(Calendar.HOUR_OF_DAY) * MINUTES_PER_HOUR + pickup.get(Calendar.MINUTE)
}

internal fun pickupTimeToday(minutes: Int?, today: Calendar): Date? {
    if (minutes == null || minutes !in 0 until 24 * MINUTES_PER_HOUR) return null
    return try {
        val time = (today.clone() as Calendar).apply {
            isLenient = false
            set(Calendar.HOUR_OF_DAY, minutes / MINUTES_PER_HOUR)
            set(Calendar.MINUTE, minutes % MINUTES_PER_HOUR)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        time.time
    } catch (_: IllegalArgumentException) {
        null
    }
}
