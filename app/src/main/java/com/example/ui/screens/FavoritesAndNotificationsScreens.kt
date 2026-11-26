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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.RestaurantRatingSummary
import com.example.data.model.UiState
import com.example.data.model.normalizeRestaurantKey
import com.example.ui.auth.GuestLockedCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.JobCard
import com.example.ui.components.formatTimestamp

@Composable
fun FavoritesScreen(
    jobsState: UiState<List<JobListing>>,
    favoriteIds: List<String>,
    isGuest: Boolean,
    restaurantSummaries: Map<String, RestaurantRatingSummary>,
    onRequireAuth: () -> Unit,
    onJobClick: (JobListing) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isGuest) {
        GuestLockedCard(
            icon = Icons.Rounded.FavoriteBorder,
            title = stringResource(R.string.favorites_title),
            description = stringResource(R.string.guest_favorites_locked_desc),
            buttonTag = "guest_favorites_sign_in_button",
            onSignInClick = onRequireAuth,
            modifier = modifier
        )
        return
    }

    val favoriteJobs = remember(jobsState, favoriteIds) {
        val all = (jobsState as? UiState.Success)?.data.orEmpty()
        val favSet = favoriteIds.toSet()
        all.filter { it.id in favSet }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.favorites_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
        }

        when (jobsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }
            }
            is UiState.Error -> {
                item { ErrorStateView(message = jobsState.message) }
            }
            is UiState.Success -> {
                if (favoriteJobs.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Rounded.FavoriteBorder,
                            title = stringResource(R.string.favorites_empty_title),
                            description = stringResource(R.string.favorites_empty_desc)
                        )
                    }
                } else {
                    items(favoriteJobs, key = { it.id }) { job ->
                        JobCard(
                            job = job,
                            isFavorite = true,
                            onToggleFavorite = { onToggleFavorite(job.id) },
                            onClick = { onJobClick(job) },
                            ratingSummary = restaurantSummaries[normalizeRestaurantKey(job.restaurant)]
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    notificationsState: UiState<List<JobNotification>>,
    onMarkNotificationsRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(notificationsState) {
        if (notificationsState is UiState.Success) {
            onMarkNotificationsRead()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.notifications_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
        }

        when (notificationsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }
            }
            is UiState.Error -> {
                item { ErrorStateView(message = notificationsState.message) }
            }
            is UiState.Success -> {
                val items = notificationsState.data
                if (items.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Rounded.NotificationsOff,
                            title = stringResource(R.string.notifications_empty_title),
                            description = stringResource(R.string.notifications_empty_desc)
                        )
                    }
                } else {
                    items(items, key = { it.id }) { notif ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Notifications,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = notif.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = notif.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatTimestamp(notif.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
