package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoogleAuthHelper
import com.example.data.GoogleSignInOutcome
import com.example.ui.LocalAppStrings
import com.example.ui.components.LogoLoadingCard
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.appTestTag
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.i18n.transportUiStr
import com.example.ui.design.ErrorState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.rememberSampledDrawablePainter
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    isCheckingAutoSignIn: Boolean,
    useFirestoreDataSource: Boolean,
    onFirebaseSignInSuccess: () -> Unit,
    onEnterDemoMode: () -> Unit,
    isSetupIncomplete: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        if (isCheckingAutoSignIn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                LogoLoadingCard(message = strings.str(R.string.loading_routes))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DesignSpacing.screenMargin, vertical = DesignSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .height(172.dp)
                        .clip(com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 20))
                ) {
                    val heroPainter = rememberSampledDrawablePainter(
                        resId = R.drawable.img_driver_bus_hero_1797093787000,
                        targetWidth = maxWidth,
                        targetHeight = 172.dp
                    )
                    Image(
                        painter = heroPainter,
                        contentDescription = strings.str(R.string.sign_in_title),
                        modifier = Modifier
                            .fillMaxSize()
                            .appTestTag("auth_hero_image"),
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(modifier = Modifier.height(DesignSpacing.xl))

                InfoCard(modifier = Modifier.appTestTag("auth_card")) {
                    Text(
                        text = strings.str(R.string.sign_in_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.str(R.string.sign_in_subtitle),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            Text(
                                text = strings.str(R.string.sign_in_explanation),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = transportUiStr(
                                    strings.isHindi,
                                    "आपका स्कूल आपको आज के बस रूट और छात्रों की सूची देखने के लिए एक लिंक कोड देता है।",
                                    "Your school provides a link code so you can access today's bus route and student roster."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isSetupIncomplete) {
                        Box(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
                            ErrorState(
                                title = strings.str(R.string.setup_incomplete_title),
                                message = strings.str(R.string.setup_incomplete_message),
                                modifier = Modifier.appTestTag("setup_incomplete_error")
                            )
                        }
                    } else if (!authError.isNullOrBlank()) {
                        Box(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
                            ErrorState(
                                title = strings.str(R.string.sign_in_title),
                                message = authError.orEmpty()
                            )
                        }
                    }

                    PrimaryButton(
                        text = strings.str(R.string.sign_in_with_google),
                        onClick = {
                            if (isSigningIn) return@PrimaryButton
                            authError = null
                            isSigningIn = true
                            scope.launch {
                                when (val tokenOutcome = GoogleAuthHelper.requestInteractiveGoogleIdToken(context)) {
                                    is GoogleSignInOutcome.Success -> {
                                        val fbRes = GoogleAuthHelper.signInToFirebaseWithIdToken(
                                            context,
                                            tokenOutcome.idToken
                                        )
                                        isSigningIn = false
                                        if (fbRes.isSuccess) {
                                            onFirebaseSignInSuccess()
                                        } else {
                                            authError = fbRes.exceptionOrNull()?.localizedMessage
                                                ?: strings.str(R.string.error_load_generic_message)
                                        }
                                    }
                                    is GoogleSignInOutcome.Cancelled -> {
                                        isSigningIn = false
                                    }
                                    is GoogleSignInOutcome.Error -> {
                                        isSigningIn = false
                                        authError = tokenOutcome.message
                                    }
                                }
                            }
                        },
                        enabled = !isSigningIn && !isSetupIncomplete,
                        isLoading = isSigningIn,
                        leadingIcon = Icons.AutoMirrored.Rounded.Login,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("google_sign_in_button")
                    )

                    TextButton(
                        onClick = onEnterDemoMode,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = DesignTouch.minTarget)
                            .appTestTag("demo_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null, // decorative alongside text
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(DesignSpacing.xs))
                        Text(
                            text = strings.str(R.string.continue_demo_mode),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (!useFirestoreDataSource) {
                        Text(
                            text = strings.str(R.string.demo_mode_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
