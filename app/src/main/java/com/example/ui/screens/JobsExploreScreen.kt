package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.IraqiConstants
import com.example.data.model.IraqiConstants.effectiveRestaurantType
import com.example.data.model.IraqiConstants.effectiveSpecialty
import com.example.data.model.JobListing
import com.example.data.model.RestaurantRatingSummary
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.normalizeRestaurantKey
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.JobCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JobsExploreScreen(
    jobsState: UiState<List<JobListing>>,
    userProfile: UserProfile?,
    isGuest: Boolean,
    isAdmin: Boolean,
    appConfig: AppConfig,
    restaurantSummaries: Map<String, RestaurantRatingSummary>,
    onJobClick: (JobListing) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onNavigateToPublish: () -> Unit,
    onOpenAuthSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCity by remember { mutableStateOf<String?>(null) }
    var selectedRestaurantType by remember { mutableStateOf<String?>(null) }
    var selectedSpecialty by remember { mutableStateOf<String?>(null) }
    var selectedShift by remember { mutableStateOf<String?>(null) }

    val favoriteIds = userProfile?.favoriteJobIds.orEmpty()
    val hasActiveFilters = selectedCity != null ||
        selectedRestaurantType != null ||
        selectedSpecialty != null ||
        selectedShift != null ||
        searchQuery.isNotBlank()

    val clearFilters: () -> Unit = {
        searchQuery = ""
        selectedCity = null
        selectedRestaurantType = null
        selectedSpecialty = null
        selectedShift = null
    }

    val filteredJobs by remember(
        jobsState,
        searchQuery,
        selectedCity,
        selectedRestaurantType,
        selectedSpecialty,
        selectedShift
    ) {
        derivedStateOf {
            val all = (jobsState as? UiState.Success)?.data.orEmpty()
            val q = searchQuery.trim()
            all.filter { job ->
                val matchesQuery = q.isBlank() ||
                    job.title.contains(q, ignoreCase = true) ||
                    job.restaurant.contains(q, ignoreCase = true) ||
                    job.notes.contains(q, ignoreCase = true) ||
                    job.effectiveRestaurantType().contains(q, ignoreCase = true) ||
                    job.effectiveSpecialty().contains(q, ignoreCase = true)
                val matchesCity = selectedCity == null || job.city == selectedCity
                val matchesRestaurantType = selectedRestaurantType == null ||
                    job.effectiveRestaurantType() == selectedRestaurantType
                val matchesSpecialty = selectedSpecialty == null ||
                    job.effectiveSpecialty() == selectedSpecialty
                val matchesShift = selectedShift == null || job.shift == selectedShift
                matchesQuery && matchesCity && matchesRestaurantType && matchesSpecialty && matchesShift
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HeroWelcomeCard(
                userName = userProfile?.fullName.orEmpty(),
                isGuest = isGuest,
                isAdmin = isAdmin,
                appTitle = appConfig.appTitle,
                onPublishClick = onNavigateToPublish,
                onSignInClick = onOpenAuthSheet
            )
        }

        item {
            AnimatedVisibility(visible = appConfig.bannerEnabled && appConfig.bannerText.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = appConfig.bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.search_jobs_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_jobs_input")
            )
        }

        stickyHeader {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactFilterDropdown(
                            label = stringResource(R.string.filter_city_label),
                            selectedValue = selectedCity,
                            options = IraqiConstants.GOVERNORATES,
                            allLabel = stringResource(R.string.filter_all_option),
                            testTag = "filter_city_dropdown",
                            onSelected = { selectedCity = it },
                            modifier = Modifier.weight(1f)
                        )
                        CompactFilterDropdown(
                            label = stringResource(R.string.filter_restaurant_type_label),
                            selectedValue = selectedRestaurantType,
                            options = IraqiConstants.RESTAURANT_TYPES,
                            allLabel = stringResource(R.string.filter_all_option),
                            testTag = "filter_restaurant_type_dropdown",
                            onSelected = { selectedRestaurantType = it },
                            modifier = Modifier.weight(1f)
                        )
                        CompactFilterDropdown(
                            label = stringResource(R.string.filter_specialty_label),
                            selectedValue = selectedSpecialty,
                            options = IraqiConstants.SPECIALTIES,
                            allLabel = stringResource(R.string.filter_all_option),
                            testTag = "filter_specialty_dropdown",
                            onSelected = { selectedSpecialty = it },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            FilterChip(
                                selected = selectedShift == null,
                                onClick = { selectedShift = null },
                                label = { Text(stringResource(R.string.all_shifts)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                        items(IraqiConstants.SHIFTS) { shift ->
                            FilterChip(
                                selected = selectedShift == shift,
                                onClick = { selectedShift = if (selectedShift == shift) null else shift },
                                label = { Text(shift) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }
        }

        when (jobsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    ErrorStateView(message = jobsState.message)
                }
            }

            is UiState.Success -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filteredJobs.size} ${stringResource(R.string.jobs_count_suffix)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasActiveFilters) {
                            TextButton(
                                onClick = clearFilters,
                                modifier = Modifier.testTag("clear_filters_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FilterListOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(stringResource(R.string.filter_clear_all))
                            }
                        }
                    }
                }

                if (filteredJobs.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmptyStateView(
                                icon = Icons.Rounded.RestaurantMenu,
                                title = stringResource(R.string.empty_jobs_title),
                                description = stringResource(R.string.empty_jobs_desc)
                            )
                            if (hasActiveFilters) {
                                OutlinedButton(
                                    onClick = clearFilters,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(R.string.filter_clear_all))
                                }
                            }
                        }
                    }
                } else {
                    items(filteredJobs, key = { it.id }) { job ->
                        JobCard(
                            job = job,
                            isFavorite = favoriteIds.contains(job.id),
                            onToggleFavorite = { onToggleFavorite(job.id) },
                            onClick = { onJobClick(job) },
                            ratingSummary = restaurantSummaries[normalizeRestaurantKey(job.restaurant)]
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HeroWelcomeCard(
    userName: String,
    isGuest: Boolean,
    isAdmin: Boolean,
    appTitle: String,
    onPublishClick: () -> Unit,
    onSignInClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(22.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_hospitality_1795384133179),
            contentDescription = appTitle,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.85f),
                            Color.Black.copy(alpha = 0.45f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (userName.isNotBlank()) "أهلاً $userName" else "أهلاً بك",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = appTitle.ifBlank { stringResource(R.string.app_name) },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isAdmin) {
                    FilledTonalButton(
                        onClick = onPublishClick,
                        modifier = Modifier.testTag("hero_publish_job_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.nav_publish))
                    }
                }

                if (isGuest) {
                    FilledTonalButton(
                        onClick = onSignInClick,
                        modifier = Modifier.testTag("hero_sign_in_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("تسجيل الدخول")
                    }
                }
            }
        }
    }
}
