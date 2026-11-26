package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.model.AppConfig
import com.example.data.model.JobApplication
import com.example.data.model.RestaurantRating
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.auth.GuestLockedCard
import com.example.ui.components.AppearanceSettingsCard
import com.example.ui.components.CvAttachmentSummaryBox
import com.example.ui.components.CvEditorModalSheet
import com.example.ui.components.CvManagementCard
import com.example.ui.components.GovernorateDropdown
import com.example.ui.components.RateRestaurantDialog
import com.example.ui.components.StarsDisplayRow
import com.example.ui.components.formatTimestamp
import com.example.ui.components.openWhatsApp
import com.example.ui.components.resolveCvDisplayName
import com.example.ui.components.takePersistableUriPermissionSafely

@Composable
fun ProfileScreen(
    userEmail: String,
    userProfile: UserProfile?,
    isGuest: Boolean,
    myApplicationsState: UiState<List<JobApplication>>,
    ratingsByAppId: Map<String, RestaurantRating>,
    appConfig: AppConfig,
    isSubmitting: Boolean,
    onConfirmApplicationHired: (String) -> Unit,
    onSubmitRating: (
        application: JobApplication,
        stars: Int,
        comment: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onRequireAuth: () -> Unit,
    onSaveProfile: (fullName: String, phone: String, city: String, onError: (String) -> Unit) -> Unit,
    onSaveCv: (
        cvSpecialty: String,
        cvExperienceYears: String,
        cvSkills: String,
        cvAvailability: String,
        cvFileName: String,
        cvFileUri: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (isGuest || userProfile == null) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                AppearanceSettingsCard(
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = onToggleDarkMode
                )
            }
            item {
                GuestLockedCard(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.profile_title),
                    description = stringResource(R.string.guest_profile_locked_desc),
                    buttonTag = "guest_profile_sign_in_button",
                    onSignInClick = onRequireAuth,
                    fillContainer = false,
                    extraContent = {
                        OutlinedButton(
                            onClick = {
                                openWhatsApp(context, appConfig.whatsapp, "مرحباً، أحتاج مساعدة في تطبيق وظائف المطاعم")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.profile_support_whatsapp))
                        }
                    }
                )
            }
        }
        return
    }

    var fullName by remember(userProfile) { mutableStateOf(userProfile.fullName) }
    var phone by remember(userProfile) { mutableStateOf(userProfile.phone) }
    var city by remember(userProfile) { mutableStateOf(userProfile.city) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var ratingTargetApp by remember { mutableStateOf<JobApplication?>(null) }
    var ratingError by remember { mutableStateOf<String?>(null) }
    var showCvEditor by remember { mutableStateOf(false) }
    var cvError by remember { mutableStateOf<String?>(null) }
    var pendingFilePickedCallback by remember { mutableStateOf<((String, String) -> Unit)?>(null) }

    val cvFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val callback = pendingFilePickedCallback
        pendingFilePickedCallback = null
        if (uri != null) {
            takePersistableUriPermissionSafely(context, uri)
            val displayName = resolveCvDisplayName(context, uri)
            val uriString = uri.toString()
            if (callback != null) {
                callback(displayName, uriString)
            } else {
                onSaveCv(
                    userProfile.cvSpecialty,
                    userProfile.cvExperienceYears,
                    userProfile.cvSkills,
                    userProfile.cvAvailability,
                    displayName,
                    uriString,
                    { onShowMessage(context.getString(R.string.cv_file_saved_snackbar)) },
                    { err -> onShowMessage(err) }
                )
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AppearanceSettingsCard(
                isDarkMode = isDarkMode,
                onToggleDarkMode = onToggleDarkMode
            )
        }
        item {
            CvManagementCard(
                userProfile = userProfile,
                isSubmitting = isSubmitting,
                onOpenCvEditor = {
                    cvError = null
                    showCvEditor = true
                },
                onPickCvFile = {
                    pendingFilePickedCallback = null
                    cvFilePickerLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "image/*",
                            "application/msword",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        )
                    )
                },
                onRemoveCvFile = {
                    onSaveCv(
                        userProfile.cvSpecialty,
                        userProfile.cvExperienceYears,
                        userProfile.cvSkills,
                        userProfile.cvAvailability,
                        "",
                        "",
                        { onShowMessage(context.getString(R.string.cv_cleared_snackbar)) },
                        { err -> onShowMessage(err) }
                    )
                },
                onPreviewError = onShowMessage
            )
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = userProfile?.fullName?.ifBlank { "مستخدم" } ?: "مستخدم",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            if (userEmail.isNotBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.profile_edit_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it; errorMsg = null },
                        label = { Text(stringResource(R.string.onboarding_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; errorMsg = null },
                        label = { Text(stringResource(R.string.onboarding_phone_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_phone_input")
                    )

                    GovernorateDropdown(
                        selectedCity = city,
                        onCitySelected = { city = it },
                        label = stringResource(R.string.onboarding_city_label),
                        allowEmpty = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            onSaveProfile(fullName, phone, city) { err ->
                                errorMsg = err
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_save_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.profile_save_button))
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { openWhatsApp(context, appConfig.whatsapp, "مرحباً، أحتاج مساعدة في تطبيق وظائف المطاعم") },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_support_whatsapp))
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sign_out_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_sign_out))
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.profile_my_applications),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
        }

        val apps = (myApplicationsState as? UiState.Success)?.data.orEmpty()
        if (apps.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "لم ترسل أي طلب تقديم داخلي بعد.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(apps, key = { it.id }) { app ->
                val isHired = app.status == "hired"
                val existingRating = ratingsByAppId[app.id]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${app.jobTitle} - ${app.restaurant}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = if (isHired) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isHired) R.string.app_status_hired else R.string.app_status_submitted
                                    ),
                                    color = if (isHired) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = app.bio,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CvAttachmentSummaryBox(
                            cvFileName = app.cvFileName,
                            cvSnapshot = app.cvSnapshot
                        )
                        Text(
                            text = "تاريخ التقديم: ${formatTimestamp(app.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (!isHired) {
                            OutlinedButton(
                                onClick = { onConfirmApplicationHired(app.id) },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("confirm_hired_button_${app.id}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.confirm_hired_action))
                            }
                        } else if (existingRating == null) {
                            Button(
                                onClick = {
                                    ratingError = null
                                    ratingTargetApp = app
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("rate_restaurant_button_${app.id}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.rate_restaurant_button))
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Verified,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.rated_badge_label),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        StarsDisplayRow(stars = existingRating.stars, starSize = 15.dp)
                                    }
                                    if (existingRating.comment.isNotBlank()) {
                                        Text(
                                            text = existingRating.comment,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    ratingTargetApp?.let { targetApp ->
        RateRestaurantDialog(
            application = targetApp,
            isSubmitting = isSubmitting,
            errorMessage = ratingError,
            onDismiss = {
                ratingTargetApp = null
                ratingError = null
            },
            onSubmit = { stars, comment ->
                ratingError = null
                onSubmitRating(
                    targetApp,
                    stars,
                    comment,
                    {
                        ratingTargetApp = null
                        ratingError = null
                    },
                    { err -> ratingError = err }
                )
            }
        )
    }

    if (showCvEditor) {
        CvEditorModalSheet(
            userProfile = userProfile,
            isSubmitting = isSubmitting,
            errorMessage = cvError,
            onPickFileClick = { onPicked ->
                pendingFilePickedCallback = onPicked
                cvFilePickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "image/*",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    )
                )
            },
            onDismiss = {
                showCvEditor = false
                cvError = null
            },
            onSaveCv = { spec, exp, skills, avail, fName, fUri ->
                cvError = null
                onSaveCv(
                    spec,
                    exp,
                    skills,
                    avail,
                    fName,
                    fUri,
                    {
                        showCvEditor = false
                        cvError = null
                        onShowMessage(context.getString(R.string.cv_saved_snackbar))
                    },
                    { err -> cvError = err }
                )
            },
            onClearCv = {
                cvError = null
                onSaveCv(
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    {
                        showCvEditor = false
                        cvError = null
                        onShowMessage(context.getString(R.string.cv_cleared_snackbar))
                    },
                    { err -> cvError = err }
                )
            }
        )
    }
}
