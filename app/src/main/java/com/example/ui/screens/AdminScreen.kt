package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Star
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.IraqiConstants
import com.example.data.model.IraqiConstants.effectiveRestaurantType
import com.example.data.model.IraqiConstants.effectiveSpecialty
import com.example.data.model.JobApplication
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.PendingJob
import com.example.data.model.RestaurantRating
import com.example.data.model.UiState
import com.example.ui.components.CategoryDropdown
import com.example.ui.components.CvAttachmentSummaryBox
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GovernorateDropdown
import com.example.ui.components.ShiftChipsSelector
import com.example.ui.components.StarsDisplayRow
import com.example.ui.components.dialPhone
import com.example.ui.components.formatTimestamp
import com.example.ui.components.openWhatsApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    pendingJobsState: UiState<List<PendingJob>>,
    publishedJobsState: UiState<List<JobListing>>,
    applicationsState: UiState<List<JobApplication>>,
    notificationsState: UiState<List<JobNotification>>,
    ratingsState: UiState<List<RestaurantRating>>,
    appConfig: AppConfig,
    isSubmitting: Boolean,
    onApprovePending: (PendingJob) -> Unit,
    onRejectPending: (pendingId: String, reason: String) -> Unit,
    onDeletePending: (String) -> Unit = {},
    onPublishDirect: (
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        age: String,
        salary: String,
        experience: String,
        notes: String,
        phone: String
    ) -> Unit,
    onFetchPublishedJobPhone: suspend (JobListing) -> String = { it.phone },
    onUpdatePublishedJob: (
        jobId: String,
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        age: String,
        salary: String,
        experience: String,
        notes: String,
        phone: String,
        notifyUsers: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeletePublishedJob: (String) -> Unit,
    onMarkApplicationHired: (String) -> Unit,
    onDeleteRating: (String) -> Unit,
    onSendNotification: (title: String, body: String) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onSaveConfig: (
        appTitle: String,
        whatsapp: String,
        email: String,
        bannerText: String,
        bannerEnabled: Boolean,
        quickApplyEnabled: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val pendingList = (pendingJobsState as? UiState.Success)?.data.orEmpty()
    val pendingCount = pendingList.count { it.status == "pending" }

    var editingPending by remember { mutableStateOf<PendingJob?>(null) }
    var rejectingPending by remember { mutableStateOf<PendingJob?>(null) }
    var deletingPending by remember { mutableStateOf<PendingJob?>(null) }
    var showDirectPublishDialog by remember { mutableStateOf(false) }

    var editingPublishedJob by remember { mutableStateOf<JobListing?>(null) }
    var editingPublishedJobPhone by remember { mutableStateOf("") }
    var isPublishedPhoneLoading by remember { mutableStateOf(false) }

    LaunchedEffect(editingPublishedJob?.id) {
        val job = editingPublishedJob
        if (job == null) {
            editingPublishedJobPhone = ""
            isPublishedPhoneLoading = false
        } else {
            isPublishedPhoneLoading = true
            editingPublishedJobPhone = onFetchPublishedJobPhone(job)
            isPublishedPhoneLoading = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.admin_tab_pending))
                        if (pendingCount > 0) {
                            Badge { Text(pendingCount.toString()) }
                        }
                    }
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.admin_tab_jobs)) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(stringResource(R.string.admin_tab_apps)) }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text(stringResource(R.string.admin_tab_ratings)) }
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text(stringResource(R.string.admin_tab_settings)) }
            )
        }

        when (selectedTab) {
            0 -> AdminPendingTab(
                pendingList = pendingList,
                isSubmitting = isSubmitting,
                onApprove = onApprovePending,
                onEditAndApprove = { editingPending = it },
                onReject = { rejectingPending = it },
                onDeleteRequest = { deletingPending = it }
            )
            1 -> AdminJobsTab(
                publishedJobs = (publishedJobsState as? UiState.Success)?.data.orEmpty(),
                isSubmitting = isSubmitting,
                onOpenDirectPublish = { showDirectPublishDialog = true },
                onEditJob = { editingPublishedJob = it },
                onDeleteJob = onDeletePublishedJob
            )
            2 -> AdminApplicationsTab(
                applications = (applicationsState as? UiState.Success)?.data.orEmpty(),
                isSubmitting = isSubmitting,
                onMarkHired = onMarkApplicationHired
            )
            3 -> AdminRatingsTab(
                ratings = (ratingsState as? UiState.Success)?.data.orEmpty(),
                onDeleteRating = onDeleteRating
            )
            4 -> AdminSettingsTab(
                notifications = (notificationsState as? UiState.Success)?.data.orEmpty(),
                appConfig = appConfig,
                isSubmitting = isSubmitting,
                onSendNotification = onSendNotification,
                onDeleteNotification = onDeleteNotification,
                onSaveConfig = onSaveConfig
            )
        }
    }

    editingPending?.let { item ->
        AdminJobEditorDialog(
            titleText = "تعديل ثم نشر الوظيفة",
            confirmText = stringResource(R.string.admin_approve_publish),
            initialRestaurant = item.restaurant,
            initialTitle = item.title,
            initialRestaurantType = item.restaurantType.ifBlank { IraqiConstants.RESTAURANT_TYPES.first() },
            initialSpecialty = item.specialty.ifBlank { IraqiConstants.SPECIALTIES.first() },
            initialCity = item.city,
            initialShift = item.shift,
            initialSalary = item.salary,
            initialPhone = item.phone,
            initialAge = item.age,
            initialExperience = item.experience,
            initialNotes = item.notes,
            onDismiss = { editingPending = null },
            onConfirm = { rest, t, rt, sp, c, sh, sal, ph, ag, exp, nt, _ ->
                onApprovePending(
                    item.copy(
                        restaurant = rest,
                        title = t,
                        restaurantType = rt,
                        specialty = sp,
                        city = c,
                        shift = sh,
                        salary = sal,
                        phone = ph,
                        age = ag,
                        experience = exp,
                        notes = nt
                    )
                )
                editingPending = null
            }
        )
    }

    editingPublishedJob?.let { job ->
        AdminJobEditorDialog(
            titleText = stringResource(R.string.admin_edit_published_job_title),
            confirmText = stringResource(R.string.admin_save_job_changes),
            initialRestaurant = job.restaurant,
            initialTitle = job.title,
            initialRestaurantType = job.effectiveRestaurantType(),
            initialSpecialty = job.effectiveSpecialty(),
            initialCity = job.city,
            initialShift = job.shift,
            initialSalary = job.salary,
            initialPhone = editingPublishedJobPhone,
            initialAge = job.age,
            initialExperience = job.experience,
            initialNotes = job.notes,
            isPhoneLoading = isPublishedPhoneLoading,
            showNotifyUsersToggle = true,
            initialNotifyUsers = false,
            onDismiss = { editingPublishedJob = null },
            onConfirm = { rest, t, rt, sp, c, sh, sal, ph, ag, exp, nt, notifyUsers ->
                onUpdatePublishedJob(job.id, rest, t, rt, sp, c, sh, ag, sal, exp, nt, ph, notifyUsers)
                editingPublishedJob = null
            }
        )
    }

    deletingPending?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingPending = null },
            title = { Text(stringResource(R.string.admin_delete_pending_title)) },
            text = {
                Text(
                    text = stringResource(
                        if (item.status == "approved") {
                            R.string.admin_delete_approved_pending_message
                        } else {
                            R.string.admin_delete_pending_message
                        }
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePending(item.id)
                        deletingPending = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_pending_button")
                ) { Text(stringResource(R.string.admin_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingPending = null }) { Text("إلغاء") }
            }
        )
    }

    rejectingPending?.let { item ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingPending = null },
            title = { Text("رفض إعلان الوظيفة") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("سبب الرفض (اختياري)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectPending(item.id, reason)
                        rejectingPending = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.admin_reject)) }
            },
            dismissButton = {
                TextButton(onClick = { rejectingPending = null }) { Text("إلغاء") }
            }
        )
    }

    if (showDirectPublishDialog) {
        AdminJobEditorDialog(
            titleText = stringResource(R.string.admin_direct_publish),
            confirmText = "نشر الآن",
            initialRestaurant = "",
            initialTitle = "",
            initialRestaurantType = IraqiConstants.RESTAURANT_TYPES.first(),
            initialSpecialty = IraqiConstants.SPECIALTIES.first(),
            initialCity = IraqiConstants.GOVERNORATES.first(),
            initialShift = IraqiConstants.SHIFTS.first(),
            initialSalary = "",
            initialPhone = "",
            initialAge = "",
            initialExperience = "",
            initialNotes = "",
            onDismiss = { showDirectPublishDialog = false },
            onConfirm = { rest, t, rt, sp, c, sh, sal, ph, ag, exp, nt, _ ->
                onPublishDirect(rest, t, rt, sp, c, sh, ag, sal, exp, nt, ph)
                showDirectPublishDialog = false
            }
        )
    }
}

@Composable
private fun AdminPendingTab(
    pendingList: List<PendingJob>,
    isSubmitting: Boolean,
    onApprove: (PendingJob) -> Unit,
    onEditAndApprove: (PendingJob) -> Unit,
    onReject: (PendingJob) -> Unit,
    onDeleteRequest: (PendingJob) -> Unit
) {
    val waiting = pendingList.filter { it.status == "pending" }
    val reviewed = pendingList.filter { it.status != "pending" }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (waiting.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.CheckCircle,
                    title = "لا توجد طلبات بانتظار الموافقة",
                    description = "كل الإعلانات المرسلة من المستخدمين تمت مراجعتها."
                )
            }
        } else {
            items(waiting, key = { it.id }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.title} — ${item.restaurant}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteRequest(item) },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("delete_pending_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.admin_delete_pending_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Text(
                            text = "المرسل: ${item.submitterName} • ${item.city} • ${item.shift}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "الراتب: ${item.salary} • الهاتف: ${item.phone}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.notes.isNotBlank()) {
                            Text(
                                text = item.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApprove(item) },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("approve_pending_${item.id}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.admin_approve_publish))
                            }
                            OutlinedButton(
                                onClick = { onEditAndApprove(item) },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل", modifier = Modifier.size(16.dp))
                            }
                            OutlinedButton(
                                onClick = { onReject(item) },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "رفض", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        if (reviewed.isNotEmpty()) {
            item {
                Text(
                    text = "سجل الطلبات المراجعة (${reviewed.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(reviewed, key = { it.id }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.title} - ${item.restaurant}", style = MaterialTheme.typography.bodyMedium)
                            Text("الحالة: ${if (item.status == "approved") "تم النشر" else "مرفوض"}", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(
                            onClick = { onDeleteRequest(item) },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_pending_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.admin_delete_pending_cd),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminJobsTab(
    publishedJobs: List<JobListing>,
    isSubmitting: Boolean,
    onOpenDirectPublish: () -> Unit,
    onEditJob: (JobListing) -> Unit,
    onDeleteJob: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onOpenDirectPublish,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_direct_publish_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.admin_direct_publish))
            }
        }
        items(publishedJobs, key = { it.id }) { job ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${job.title} - ${job.restaurant}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${job.city} • ${job.shift} • ${job.salary}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onEditJob(job) },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_published_job_${job.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.admin_edit_published_job_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onDeleteJob(job.id) },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_published_job_${job.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "حذف الوظيفة",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminApplicationsTab(
    applications: List<JobApplication>,
    isSubmitting: Boolean,
    onMarkHired: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (applications.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Campaign,
                    title = "لا توجد طلبات متقدمين بعد",
                    description = "ستظهر هنا كل طلبات التقديم المرسلة على الوظائف المنشورة."
                )
            }
        } else {
            items(applications, key = { it.id }) { app ->
                val isHired = app.status == "hired"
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
                                text = "${app.applicantName} ← ${app.jobTitle} (${app.restaurant})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = if (isHired) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = stringResource(if (isHired) R.string.app_status_hired else R.string.app_status_submitted),
                                    color = if (isHired) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(app.bio, style = MaterialTheme.typography.bodySmall)
                        CvAttachmentSummaryBox(
                            cvFileName = app.cvFileName,
                            cvSnapshot = app.cvSnapshot
                        )
                        Text(
                            text = "تاريخ التقديم: ${formatTimestamp(app.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { dialPhone(context, app.applicantPhone) }) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(app.applicantPhone)
                            }
                            OutlinedButton(onClick = { openWhatsApp(context, app.applicantPhone) }) {
                                Text("واتساب")
                            }
                        }
                        if (!isHired) {
                            Button(
                                onClick = { onMarkHired(app.id) },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_mark_hired_${app.id}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.confirm_hired_action))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminRatingsTab(
    ratings: List<RestaurantRating>,
    onDeleteRating: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (ratings.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Star,
                    title = "لا توجد تقييمات مطاعم بعد",
                    description = "ستظهر هنا التقييمات الموثّقة المرسلة من المتقدمين بعد إتمام التوظيف."
                )
            }
        } else {
            items(ratings, key = { it.id }) { rating ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${rating.restaurant} — ${rating.reviewerName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StarsDisplayRow(stars = rating.stars, starSize = 16.dp)
                            if (rating.comment.isNotBlank()) {
                                Text(rating.comment, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = formatTimestamp(rating.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteRating(rating.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "حذف التقييم",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsTab(
    notifications: List<JobNotification>,
    appConfig: AppConfig,
    isSubmitting: Boolean,
    onSendNotification: (String, String) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onSaveConfig: (String, String, String, String, Boolean, Boolean) -> Unit
) {
    var notifTitle by remember { mutableStateOf("") }
    var notifBody by remember { mutableStateOf("") }

    var appTitle by remember(appConfig) { mutableStateOf(appConfig.appTitle) }
    var whatsapp by remember(appConfig) { mutableStateOf(appConfig.whatsapp) }
    var email by remember(appConfig) { mutableStateOf(appConfig.email) }
    var bannerText by remember(appConfig) { mutableStateOf(appConfig.bannerText) }
    var bannerEnabled by remember(appConfig) { mutableStateOf(appConfig.bannerEnabled) }
    var quickApplyEnabled by remember(appConfig) { mutableStateOf(appConfig.quickApplyEnabled) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("إرسال إشعار عام للمستخدمين", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = notifTitle,
                        onValueChange = { notifTitle = it },
                        label = { Text("عنوان الإشعار") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notifBody,
                        onValueChange = { notifBody = it },
                        label = { Text("محتوى الإشعار") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSendNotification(notifTitle, notifBody)
                            notifTitle = ""
                            notifBody = ""
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("إرسال الإشعار") }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("إعدادات المنصة العامة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = appTitle, onValueChange = { appTitle = it }, label = { Text("اسم المنصة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("واتساب الدعم") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("بريد الدعم") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bannerText, onValueChange = { bannerText = it }, label = { Text("نص الشريط الإعلاني") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("إظهار الشريط الإعلاني")
                        Switch(checked = bannerEnabled, onCheckedChange = { bannerEnabled = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("تفعيل التقديم السريع داخل التطبيق")
                        Switch(checked = quickApplyEnabled, onCheckedChange = { quickApplyEnabled = it })
                    }
                    Button(
                        onClick = { onSaveConfig(appTitle, whatsapp, email, bannerText, bannerEnabled, quickApplyEnabled) },
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ الإعدادات") }
                }
            }
        }

        if (notifications.isNotEmpty()) {
            item { Text("الإشعارات المرسلة", style = MaterialTheme.typography.titleSmall) }
            items(notifications, key = { it.id }) { n ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(n.body, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onDeleteNotification(n.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف الإشعار", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminJobEditorDialog(
    titleText: String,
    confirmText: String,
    initialRestaurant: String,
    initialTitle: String,
    initialRestaurantType: String,
    initialSpecialty: String,
    initialCity: String,
    initialShift: String,
    initialSalary: String,
    initialPhone: String,
    initialAge: String,
    initialExperience: String,
    initialNotes: String,
    isPhoneLoading: Boolean = false,
    showNotifyUsersToggle: Boolean = false,
    initialNotifyUsers: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        salary: String,
        phone: String,
        age: String,
        experience: String,
        notes: String,
        notifyUsers: Boolean
    ) -> Unit
) {
    var restaurant by remember { mutableStateOf(initialRestaurant) }
    var title by remember { mutableStateOf(initialTitle) }
    var restaurantType by remember { mutableStateOf(initialRestaurantType) }
    var specialty by remember { mutableStateOf(initialSpecialty) }
    var city by remember { mutableStateOf(initialCity) }
    var shift by remember { mutableStateOf(initialShift) }
    var salary by remember { mutableStateOf(initialSalary) }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    var age by remember { mutableStateOf(initialAge) }
    var experience by remember { mutableStateOf(initialExperience) }
    var notes by remember { mutableStateOf(initialNotes) }
    var notifyUsers by remember { mutableStateOf(initialNotifyUsers) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleText) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = restaurant, onValueChange = { restaurant = it }, label = { Text("المطعم *") })
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("المسمى الوظيفي *") })
                CategoryDropdown(
                    selectedValue = restaurantType,
                    options = IraqiConstants.RESTAURANT_TYPES,
                    onValueSelected = { restaurantType = it },
                    label = "نوع المطعم"
                )
                CategoryDropdown(
                    selectedValue = specialty,
                    options = IraqiConstants.SPECIALTIES,
                    onValueSelected = { specialty = it },
                    label = "التخصص"
                )
                GovernorateDropdown(selectedCity = city, onCitySelected = { city = it }, label = "المحافظة *")
                ShiftChipsSelector(selectedShift = shift, onShiftSelected = { shift = it })
                OutlinedTextField(value = salary, onValueChange = { salary = it }, label = { Text("الراتب *") })
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    enabled = !isPhoneLoading,
                    label = { Text("الهاتف *") },
                    trailingIcon = if (isPhoneLoading) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    supportingText = if (isPhoneLoading) {
                        { Text("جارٍ جلب رقم الهاتف المحمي...") }
                    } else null
                )
                OutlinedTextField(value = age, onValueChange = { age = it }, label = { Text("العمر") })
                OutlinedTextField(value = experience, onValueChange = { experience = it }, label = { Text("الخبرة") })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") })
                if (showNotifyUsersToggle) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_notify_users_on_update),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.admin_notify_users_on_update_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = notifyUsers,
                                onCheckedChange = { notifyUsers = it },
                                modifier = Modifier.testTag("edit_job_notify_users_switch")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isPhoneLoading,
                onClick = {
                    onConfirm(
                        restaurant,
                        title,
                        restaurantType,
                        specialty,
                        city,
                        shift,
                        salary,
                        phone,
                        age,
                        experience,
                        notes,
                        notifyUsers
                    )
                },
                modifier = Modifier.testTag("admin_job_editor_confirm_button")
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
