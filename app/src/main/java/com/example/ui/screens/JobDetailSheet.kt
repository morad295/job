package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.components.shareJobDetails
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Checkbox
import com.example.data.model.IraqiConstants.effectiveRestaurantType
import com.example.data.model.IraqiConstants.effectiveSpecialty
import com.example.data.model.JobListing
import com.example.data.model.RestaurantRatingSummary
import com.example.data.model.UserProfile
import com.example.data.model.buildAutoApplicationBio
import com.example.data.model.buildCvSummaryText
import com.example.data.model.hasSavedCv
import com.example.ui.components.RestaurantRatingsSection
import com.example.ui.components.dialPhone
import com.example.ui.components.openWhatsApp
import com.example.ui.components.resolveCvDisplayName
import com.example.ui.components.takePersistableUriPermissionSafely

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobDetailSheet(
    job: JobListing,
    isFavorite: Boolean,
    isAuthenticated: Boolean,
    contactPhone: String?,
    isContactLoading: Boolean,
    quickApplyEnabled: Boolean,
    userProfile: UserProfile?,
    isSubmitting: Boolean,
    ratingSummary: RestaurantRatingSummary? = null,
    onDismiss: () -> Unit,
    onRequireAuth: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSubmitApplication: (
        applicantName: String,
        applicantPhone: String,
        bio: String,
        cvFileName: String,
        cvSnapshot: String,
        saveAsDefaultCv: Boolean,
        cvFileUri: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showApplyForm by remember { mutableStateOf(false) }

    val hasSavedCv = userProfile?.hasSavedCv() == true
    val autoBio = remember(userProfile) {
        if (userProfile != null && userProfile.hasSavedCv()) {
            userProfile.buildAutoApplicationBio()
        } else {
            ""
        }
    }
    val autoSnapshot = remember(userProfile) {
        if (userProfile != null && userProfile.hasSavedCv()) {
            userProfile.buildCvSummaryText()
        } else {
            ""
        }
    }

    var applicantName by remember(userProfile) {
        mutableStateOf(userProfile?.fullName.orEmpty())
    }
    var applicantPhone by remember(userProfile) {
        mutableStateOf(userProfile?.phone.orEmpty())
    }
    var bio by remember(job.id, autoBio) { mutableStateOf(autoBio) }
    var cvFileName by remember(job.id, userProfile?.cvFileName) {
        mutableStateOf(userProfile?.cvFileName.orEmpty())
    }
    var cvFileUri by remember(job.id, userProfile?.cvFileUri) {
        mutableStateOf(userProfile?.cvFileUri.orEmpty())
    }
    var saveAsDefaultCv by remember(job.id, hasSavedCv) { mutableStateOf(!hasSavedCv) }
    var formError by remember { mutableStateOf<String?>(null) }

    val resolvedPhone = contactPhone.orEmpty().ifBlank { job.phone }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            takePersistableUriPermissionSafely(context, uri)
            cvFileName = resolveCvDisplayName(context, uri)
            cvFileUri = uri.toString()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = job.restaurant,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            shareJobDetails(
                                context = context,
                                job = job,
                                contactPhone = if (isAuthenticated) resolvedPhone else ""
                            )
                        },
                        modifier = Modifier.testTag("detail_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.share_job_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isAuthenticated) onToggleFavorite() else onRequireAuth()
                        },
                        modifier = Modifier.testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "المفضلة",
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DetailRow(stringResource(R.string.job_city_label), job.city)
                    val resolvedType = job.effectiveRestaurantType()
                    if (resolvedType.isNotBlank()) {
                        DetailRow(stringResource(R.string.filter_restaurant_type_label), resolvedType)
                    }
                    val resolvedSpecialty = job.effectiveSpecialty()
                    if (resolvedSpecialty.isNotBlank()) {
                        DetailRow(stringResource(R.string.filter_specialty_label), resolvedSpecialty)
                    }
                    DetailRow(stringResource(R.string.job_shift_label), job.shift)
                    DetailRow(stringResource(R.string.job_salary_label), job.salary)
                    if (job.age.isNotBlank()) {
                        DetailRow(stringResource(R.string.job_age_label), job.age)
                    }
                    if (job.experience.isNotBlank()) {
                        DetailRow(stringResource(R.string.job_experience_label), job.experience)
                    }
                    DetailRow(
                        label = stringResource(R.string.job_phone_label),
                        value = when {
                            !isAuthenticated -> stringResource(R.string.guest_contact_locked)
                            isContactLoading -> "جارٍ التحميل…"
                            resolvedPhone.isNotBlank() -> resolvedPhone
                            else -> "غير متوفر"
                        }
                    )
                    if (job.notes.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Text(
                            text = stringResource(R.string.job_notes_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = job.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            RestaurantRatingsSection(summary = ratingSummary)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (!isAuthenticated) {
                            onRequireAuth()
                        } else if (resolvedPhone.isNotBlank()) {
                            dialPhone(context, resolvedPhone)
                        }
                    },
                    enabled = !isAuthenticated || (!isContactLoading && resolvedPhone.isNotBlank()),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_call_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.call_now),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (!isAuthenticated) {
                            onRequireAuth()
                        } else if (resolvedPhone.isNotBlank()) {
                            openWhatsApp(
                                context,
                                resolvedPhone,
                                "مرحباً، بخصوص إعلان وظيفة (${job.title}) في (${job.restaurant})"
                            )
                        }
                    },
                    enabled = !isAuthenticated || (!isContactLoading && resolvedPhone.isNotBlank()),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_whatsapp_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.whatsapp_now),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {
                        shareJobDetails(
                            context = context,
                            job = job,
                            contactPhone = if (isAuthenticated) resolvedPhone else ""
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_share_action_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.share_job_action),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (quickApplyEnabled) {
                if (!showApplyForm || !isAuthenticated) {
                    Button(
                        onClick = {
                            if (isAuthenticated) showApplyForm = true else onRequireAuth()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("open_quick_apply_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAuthenticated) {
                                stringResource(R.string.apply_in_app)
                            } else {
                                "سجّل الدخول للتقديم والاتصال"
                            }
                        )
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.apply_sheet_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            if (hasSavedCv) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auto_attached_cv_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = stringResource(R.string.cv_auto_attached_title),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = autoSnapshot.ifBlank {
                                                    stringResource(R.string.cv_auto_attached_desc)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = applicantName,
                                onValueChange = { applicantName = it; formError = null },
                                label = { Text(stringResource(R.string.apply_name_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_name_input")
                            )

                            OutlinedTextField(
                                value = applicantPhone,
                                onValueChange = { applicantPhone = it; formError = null },
                                label = { Text(stringResource(R.string.apply_phone_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_phone_input")
                            )

                            OutlinedTextField(
                                value = bio,
                                onValueChange = { bio = it; formError = null },
                                label = { Text(stringResource(R.string.apply_bio_label)) },
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_bio_input")
                            )

                            OutlinedButton(
                                onClick = {
                                    filePickerLauncher.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "image/*",
                                            "application/msword",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (cvFileName.isBlank()) {
                                        stringResource(R.string.apply_pick_cv)
                                    } else {
                                        "الملف المرفق: $cvFileName"
                                    }
                                )
                            }

                            if (!hasSavedCv) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = saveAsDefaultCv,
                                        onCheckedChange = { saveAsDefaultCv = it }
                                    )
                                    Text(
                                        text = stringResource(R.string.cv_save_for_future_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (formError != null) {
                                Text(
                                    text = formError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Button(
                                onClick = {
                                    val snapshotToSend = autoSnapshot.ifBlank { bio.trim() }.take(600)
                                    val effectiveFileName = cvFileName.ifBlank {
                                        if (hasSavedCv) "نموذج سيرة ذاتية مبسط" else ""
                                    }
                                    onSubmitApplication(
                                        applicantName,
                                        applicantPhone,
                                        bio,
                                        effectiveFileName,
                                        snapshotToSend,
                                        !hasSavedCv && saveAsDefaultCv,
                                        cvFileUri,
                                        {
                                            showApplyForm = false
                                            onDismiss()
                                        },
                                        { err -> formError = err }
                                    )
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("apply_submit_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(stringResource(R.string.apply_submit))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}
