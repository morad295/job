package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.IraqiConstants
import com.example.data.model.PendingJob
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.auth.GuestLockedCard
import com.example.ui.components.CategoryDropdown
import com.example.ui.components.GovernorateDropdown
import com.example.ui.components.PendingJobStatusCard
import com.example.ui.components.ShiftChipsSelector

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishJobScreen(
    userProfile: UserProfile?,
    isGuest: Boolean,
    myPendingJobsState: UiState<List<PendingJob>>,
    isSubmitting: Boolean,
    onRequireAuth: () -> Unit,
    onSubmitJob: (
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
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onDeletePendingJob: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isGuest) {
        GuestLockedCard(
            icon = Icons.Rounded.AddBusiness,
            title = stringResource(R.string.publish_screen_title),
            description = stringResource(R.string.guest_publish_locked_desc),
            buttonTag = "guest_publish_sign_in_button",
            onSignInClick = onRequireAuth,
            modifier = modifier
        )
        return
    }

    var restaurant by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var restaurantType by remember { mutableStateOf(IraqiConstants.RESTAURANT_TYPES.first()) }
    var specialty by remember { mutableStateOf(IraqiConstants.SPECIALTIES.first()) }
    var city by remember(userProfile) {
        mutableStateOf(userProfile?.city.orEmpty().ifBlank { IraqiConstants.GOVERNORATES.first() })
    }
    var shift by remember { mutableStateOf(IraqiConstants.SHIFTS.first()) }
    var salary by remember { mutableStateOf("") }
    var phone by remember(userProfile) { mutableStateOf(userProfile?.phone.orEmpty()) }
    var age by remember { mutableStateOf("") }
    var experience by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddBusiness,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(R.string.publish_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.publish_screen_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    OutlinedTextField(
                        value = restaurant,
                        onValueChange = { restaurant = it; formError = null },
                        label = { Text(stringResource(R.string.publish_restaurant_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_restaurant_input")
                    )

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; formError = null },
                        label = { Text(stringResource(R.string.publish_job_title_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_title_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IraqiConstants.COMMON_JOB_TITLES.take(8).forEach { suggestion ->
                            AssistChip(
                                onClick = { title = suggestion; formError = null },
                                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    GovernorateDropdown(
                        selectedCity = city,
                        onCitySelected = { city = it; formError = null },
                        label = stringResource(R.string.publish_city_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    CategoryDropdown(
                        selectedValue = restaurantType,
                        options = IraqiConstants.RESTAURANT_TYPES,
                        onValueSelected = { restaurantType = it; formError = null },
                        label = stringResource(R.string.publish_restaurant_type_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    CategoryDropdown(
                        selectedValue = specialty,
                        options = IraqiConstants.SPECIALTIES,
                        onValueSelected = { specialty = it; formError = null },
                        label = stringResource(R.string.publish_specialty_label),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.publish_shift_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ShiftChipsSelector(
                        selectedShift = shift,
                        onShiftSelected = { shift = it }
                    )

                    OutlinedTextField(
                        value = salary,
                        onValueChange = { salary = it; formError = null },
                        label = { Text(stringResource(R.string.publish_salary_label)) },
                        placeholder = { Text("مثال: 750,000 د.ع") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_salary_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; formError = null },
                        label = { Text(stringResource(R.string.publish_phone_label)) },
                        placeholder = { Text("07XXXXXXXXX") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_phone_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = age,
                            onValueChange = { age = it },
                            label = { Text(stringResource(R.string.publish_age_label)) },
                            placeholder = { Text("20 - 35") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = experience,
                            onValueChange = { experience = it },
                            label = { Text(stringResource(R.string.publish_experience_label)) },
                            placeholder = { Text("سنة واحدة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.publish_notes_label)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (formError != null) {
                        Text(
                            text = formError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            onSubmitJob(
                                restaurant,
                                title,
                                restaurantType,
                                specialty,
                                city,
                                shift,
                                age,
                                salary,
                                experience,
                                notes,
                                phone,
                                {
                                    restaurant = ""
                                    title = ""
                                    salary = ""
                                    age = ""
                                    experience = ""
                                    notes = ""
                                    formError = null
                                },
                                { err -> formError = err }
                            )
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("publish_submit_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.publish_submit_button))
                        }
                    }
                }
            }
        }

        val myPending = (myPendingJobsState as? UiState.Success)?.data.orEmpty()
        if (myPending.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.my_submissions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
            }
            items(myPending, key = { it.id }) { item ->
                PendingJobStatusCard(
                    pendingJob = item,
                    onDelete = { onDeletePendingJob(item.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
