package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.Lang
import com.example.data.cloud.AppRole
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.components.LicensePlate
import com.example.ui.components.RoofSign
import com.example.ui.components.rememberAsyncDrawableBitmap
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@Composable
fun AuthScreen(
    lang: Lang,
    selectedRole: AppRole,
    onSelectRole: (AppRole) -> Unit,
    onToggleLang: () -> Unit,
    onAuthSuccess: () -> Unit,
) {
    val t = stringsFor(lang)
    val r = roleStringsFor(lang)
    val extras = LocalFahrExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdropRes = if (extras.isDark) R.drawable.map_dark else R.drawable.map_light
    val backdropBitmap by rememberAsyncDrawableBitmap(resId = backdropRes, sampleSize = 2)
    val bgColor = MaterialTheme.colorScheme.background
    val overlayBrush = remember(bgColor, extras.isDark) {
        Brush.verticalGradient(
            colors = if (extras.isDark) {
                listOf(
                    bgColor.copy(alpha = 0.84f),
                    bgColor.copy(alpha = 0.96f),
                    bgColor,
                )
            } else {
                listOf(
                    bgColor.copy(alpha = 0.78f),
                    bgColor.copy(alpha = 0.95f),
                    bgColor,
                )
            },
        )
    }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        backdropBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlayBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.inset),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    onClick = onToggleLang,
                    shape = CircleShape,
                    color = extras.cardContainer,
                    border = extras.depthBorder,
                    shadowElevation = extras.cardElevation,
                    modifier = Modifier
                        .testTag("auth_language_toggle")
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = t.otherLangA11y },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = FahrSpace.inset),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FahrSpace.inline),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = t.otherLangName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FahrSpace.inset),
            ) {
                RoofSign(size = 34.sp)

                Surface(
                    shape = CircleShape,
                    color = extras.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = FahrSpace.item, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalTaxi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = t.authBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                Text(
                    text = t.authSubtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = extras.mutedForeground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = FahrSpace.stack),
                )

                LicensePlate(value = "MG TX 2026", size = 24.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(bottom = FahrSpace.stack),
                verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                // Role picker right on sign-in screen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
                ) {
                    RoleChoiceCard(
                        icon = Icons.Outlined.Person,
                        title = r.roleRider,
                        subtitle = r.authRoleHintRider,
                        selected = selectedRole == AppRole.RIDER,
                        testTag = "role_choice_rider",
                        onClick = { onSelectRole(AppRole.RIDER) },
                        modifier = Modifier.weight(1f),
                    )
                    RoleChoiceCard(
                        icon = Icons.Outlined.DirectionsCar,
                        title = r.roleDriver,
                        subtitle = r.authRoleHintDriver,
                        selected = selectedRole == AppRole.DRIVER,
                        testTag = "role_choice_driver",
                        onClick = { onSelectRole(AppRole.DRIVER) },
                        modifier = Modifier.weight(1f),
                    )
                }

                errorMessage?.let { msg ->
                    Card(
                        shape = RoundedCornerShape(FahrRadius.control),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(FahrSpace.item),
                        )
                    }
                }

                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        val credentialManager = CredentialManager.create(context)
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            },
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(FahrRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.signFill,
                        contentColor = extras.signInk,
                        disabledContainerColor = extras.signFill.copy(alpha = 0.6f),
                        disabledContentColor = extras.signInk.copy(alpha = 0.6f),
                    ),
                    modifier = Modifier
                        .testTag("google_sign_in_button")
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = extras.signInk,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.size(FahrSpace.stack))
                        Text(
                            text = t.authSigningIn,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.size(FahrSpace.stack))
                        Text(
                            text = if (errorMessage != null) t.authRetry else t.authButton,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }

                Text(
                    text = r.authRiderSignupNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedForeground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RoleChoiceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalFahrExtras.current
    val bg = if (selected) extras.signFill else extras.cardContainer
    val fg = if (selected) extras.signInk else MaterialTheme.colorScheme.onBackground
    val subFg = if (selected) extras.signInk.copy(alpha = 0.85f) else extras.mutedForeground
    val border = if (selected) BorderStroke(2.dp, extras.signInk) else extras.depthBorder

    Surface(
        shape = RoundedCornerShape(FahrRadius.card),
        color = bg,
        border = border,
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(FahrRadius.card))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.role = Role.RadioButton
                this.selected = selected
            }
            .heightIn(min = 84.dp),
    ) {
        Column(
            modifier = Modifier.padding(FahrSpace.item),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = fg,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subFg,
                maxLines = 2,
            )
        }
    }
}
