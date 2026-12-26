package com.example.ui.screens

import android.speech.tts.TextToSpeech
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.GeneratedTrainingSession
import com.example.model.TrainingEquipment
import com.example.model.TrainingExerciseFrame
import com.example.model.TrainingFocus
import com.example.viewmodel.ExerciseVisualState
import com.example.viewmodel.TrainingSessionState
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun TrainingStudioPane(
  trainingState: TrainingSessionState,
  exerciseVisuals: Map<Int, ExerciseVisualState>,
  onGenerateSession: (TrainingFocus, Long, TrainingEquipment, String) -> Unit,
  onGenerateVisual: (Int) -> Unit,
  onLogSession: (GeneratedTrainingSession) -> Unit,
  onOpenErrorReporter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedFocus by remember { mutableStateOf(TrainingFocus.FULL_BODY) }
  var selectedDuration by remember { mutableLongStateOf(15L) }
  var selectedEquipment by remember { mutableStateOf(TrainingEquipment.BODYWEIGHT) }
  var customGoal by remember { mutableStateOf("") }

  val durations = listOf(10L, 15L, 20L, 30L)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    contentPadding = PaddingValues(bottom = 28.dp),
  ) {
    // Transparent info note about Google AI client SDK capabilities
    item {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
              .size(18.dp)
              .padding(top = 2.dp),
          )
          Text(
            text = "Direct Veo MP4 video generation requires a server backend and isn't yet available in the Android Firebase AI Logic client SDK. This studio builds an interactive Google AI guided training player with live countdown coaching, voice cues, and optional AI-generated 16:9 form visuals.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }
    }

    // Builder card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.VideoLibrary,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text("AI Guided Training Studio", style = MaterialTheme.typography.titleLarge)
          }

          Text("Focus", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TrainingFocus.entries.forEach { focus ->
              FilterChip(
                selected = selectedFocus == focus,
                onClick = { selectedFocus = focus },
                label = { Text(focus.label) },
              )
            }
          }

          Text("Duration", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            durations.forEach { mins ->
              FilterChip(
                selected = selectedDuration == mins,
                onClick = { selectedDuration = mins },
                label = { Text("$mins min") },
              )
            }
          }

          Text("Equipment", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TrainingEquipment.entries.forEach { eq ->
              FilterChip(
                selected = selectedEquipment == eq,
                onClick = { selectedEquipment = eq },
                label = { Text(eq.label) },
              )
            }
          }

          OutlinedTextField(
            value = customGoal,
            onValueChange = { customGoal = it.take(160) },
            label = { Text("Goals or Modifications (optional)") },
            placeholder = { Text("e.g., knee-friendly, posture focus, warm-up included") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("training_goal_input"),
          )

          val isLoading = trainingState is TrainingSessionState.Loading
          Button(
            onClick = {
              onGenerateSession(selectedFocus, selectedDuration, selectedEquipment, customGoal)
            },
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("generate_training_button"),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Building Guided Session...")
            } else {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Generate Guided Training Session")
            }
          }
        }
      }
    }

    when (trainingState) {
      TrainingSessionState.Idle -> {
        item {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text("Interactive guided workouts with voice coaching", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Generate a session above to get a timed storyboard player, spoken form cues, optional AI-generated 16:9 form visuals, and 1-tap workout logging.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      TrainingSessionState.Loading -> Unit

      is TrainingSessionState.Error -> {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = trainingState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              TextButton(onClick = onOpenErrorReporter) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Report Issue")
              }
            }
          }
        }
      }

      is TrainingSessionState.Success -> {
        val session = trainingState.session
        item(key = "player_${session.title}") {
          GuidedTrainingPlayerCard(
            session = session,
            exerciseVisuals = exerciseVisuals,
            onGenerateVisual = onGenerateVisual,
            onLogSession = { onLogSession(session) },
            onOpenErrorReporter = onOpenErrorReporter,
          )
        }

        item {
          Text(
            text = "Exercise Storyboard (${session.exercises.size})",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 4.dp),
          )
        }

        items(session.exercises, key = { "ex_${session.title}_${it.index}" }) { exercise ->
          ExerciseStoryboardCard(
            exercise = exercise,
            visualState = exerciseVisuals[exercise.index] ?: ExerciseVisualState.Idle,
            onGenerateVisual = { onGenerateVisual(exercise.index) },
            onOpenErrorReporter = onOpenErrorReporter,
          )
        }
      }
    }
  }
}

@Composable
private fun GuidedTrainingPlayerCard(
  session: GeneratedTrainingSession,
  exerciseVisuals: Map<Int, ExerciseVisualState>,
  onGenerateVisual: (Int) -> Unit,
  onLogSession: () -> Unit,
  onOpenErrorReporter: () -> Unit,
) {
  val context = LocalContext.current
  var currentIndex by remember(session) { mutableIntStateOf(0) }
  var isPlaying by remember(session) { mutableStateOf(false) }
  var isRestPhase by remember(session) { mutableStateOf(false) }
  var isSessionDone by remember(session) { mutableStateOf(false) }
  var voiceEnabled by remember { mutableStateOf(true) }
  var ttsReady by remember { mutableStateOf(false) }

  val currentExercise = session.exercises.getOrElse(currentIndex) { session.exercises.first() }
  var secondsLeft by remember(session, currentIndex, isRestPhase) {
    mutableIntStateOf(if (isRestPhase) currentExercise.restSeconds else currentExercise.workSeconds)
  }

  val tts = remember(context) {
    var engine: TextToSpeech? = null
    engine = TextToSpeech(context) { status ->
      if (status == TextToSpeech.SUCCESS) {
        engine?.language = Locale.US
        ttsReady = true
      }
    }
    engine
  }

  DisposableEffect(tts) {
    onDispose {
      tts?.stop()
      tts?.shutdown()
    }
  }

  fun speak(text: String) {
    if (voiceEnabled && ttsReady) {
      tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vp_coach_${System.currentTimeMillis()}")
    }
  }

  LaunchedEffect(isPlaying, currentIndex, isRestPhase, isSessionDone) {
    if (!isPlaying || isSessionDone) return@LaunchedEffect
    if (isRestPhase) {
      speak("Rest for ${currentExercise.restSeconds} seconds. Next up: ${session.exercises.getOrNull(currentIndex + 1)?.name ?: "finish"}.")
    } else {
      speak("${currentExercise.name}. ${currentExercise.coachScript}")
    }

    while (isPlaying && secondsLeft > 0) {
      delay(1000L)
      secondsLeft -= 1
    }

    if (isPlaying && secondsLeft == 0) {
      if (!isRestPhase && currentIndex < session.exercises.lastIndex) {
        isRestPhase = true
      } else if (isRestPhase && currentIndex < session.exercises.lastIndex) {
        currentIndex += 1
        isRestPhase = false
      } else {
        isPlaying = false
        isSessionDone = true
        speak("Great work! You completed ${session.title}.")
      }
    }
  }

  val totalPhaseSeconds = (if (isRestPhase) currentExercise.restSeconds else currentExercise.workSeconds).coerceAtLeast(1)
  val progress = ((totalPhaseSeconds - secondsLeft).toFloat() / totalPhaseSeconds.toFloat()).coerceIn(0f, 1f)
  val currentVisual = exerciseVisuals[currentExercise.index] ?: ExerciseVisualState.Idle

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("guided_training_player_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(session.title, style = MaterialTheme.typography.headlineSmall)
        Text(
          text = "${session.difficulty} · ${session.totalDurationMinutes} min · ~${session.estimatedCalories} kcal · ${session.equipment.label}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        if (session.summary.isNotBlank()) {
          Text(
            text = session.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // 16:9 Stage Viewport with Crossfade between frames
      Crossfade(
        targetState = Pair(currentExercise, currentVisual),
        animationSpec = tween(350),
        label = "exerciseFrameCrossfade",
      ) { (exercise, visual) ->
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(
              Brush.linearGradient(
                listOf(
                  MaterialTheme.colorScheme.primaryContainer,
                  MaterialTheme.colorScheme.secondaryContainer,
                )
              )
            ),
          contentAlignment = Alignment.Center,
        ) {
          when (visual) {
            is ExerciseVisualState.Success -> {
              Image(
                bitmap = visual.bitmap.asImageBitmap(),
                contentDescription = "AI form illustration for ${exercise.name}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(
                        androidx.compose.ui.graphics.Color.Transparent,
                        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                      )
                    )
                  ),
              )
              Column(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .padding(14.dp),
              ) {
                Text(
                  text = if (isRestPhase) "REST" else "EXERCISE ${exercise.index + 1}/${session.exercises.size}",
                  style = MaterialTheme.typography.labelSmall,
                  color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                )
                Text(
                  text = exercise.name,
                  style = MaterialTheme.typography.titleLarge,
                  color = androidx.compose.ui.graphics.Color.White,
                )
              }
            }

            ExerciseVisualState.Loading -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
              ) {
                CircularProgressIndicator(strokeWidth = 3.dp)
                Text(
                  text = "Generating 16:9 AI form visual (may take 30–60s)…",
                  style = MaterialTheme.typography.bodySmall,
                  textAlign = TextAlign.Center,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }

            else -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(20.dp),
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(
                    text = if (isSessionDone) {
                      "COMPLETED"
                    } else if (isRestPhase) {
                      "REST & BREATHE"
                    } else {
                      "FRAME ${exercise.index + 1} OF ${session.exercises.size}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
                Text(
                  text = if (isSessionDone) "Session Complete!" else exercise.name,
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = if (isSessionDone) {
                    "Tap below to log this workout to your history."
                  } else {
                    "${exercise.targetMuscles} · ${exercise.setsRepsLabel}"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  textAlign = TextAlign.Center,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
              }
            }
          }
        }
      }

      if (currentVisual is ExerciseVisualState.Error) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = currentVisual.message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onOpenErrorReporter) {
              Text("Report Issue")
            }
          }
        }
      }

      // Countdown bar & time
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isSessionDone) "Done" else if (isRestPhase) "Rest Interval" else "Work Interval",
            style = MaterialTheme.typography.labelLarge,
            color = if (isRestPhase) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "${secondsLeft}s remaining",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        LinearProgressIndicator(
          progress = { if (isSessionDone) 1f else progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(6.dp)),
        )
      }

      // Transport Controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            voiceEnabled = !voiceEnabled
            if (!voiceEnabled) tts?.stop()
          },
          modifier = Modifier.testTag("training_voice_toggle"),
        ) {
          Icon(
            imageVector = if (voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            contentDescription = if (voiceEnabled) "Mute voice coach" else "Enable voice coach",
          )
        }
        IconButton(
          onClick = {
            if (currentIndex > 0) {
              currentIndex -= 1
              isRestPhase = false
              isSessionDone = false
            }
          },
          enabled = currentIndex > 0,
          modifier = Modifier.testTag("training_prev_button"),
        ) {
          Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous exercise")
        }
        FilledIconButton(
          onClick = {
            if (isSessionDone) {
              currentIndex = 0
              isRestPhase = false
              isSessionDone = false
              isPlaying = true
            } else {
              isPlaying = !isPlaying
              if (!isPlaying) tts?.stop()
            }
          },
          modifier = Modifier
            .size(52.dp)
            .testTag("training_play_pause_button"),
        ) {
          Icon(
            imageVector = when {
              isSessionDone -> Icons.Rounded.Replay
              isPlaying -> Icons.Rounded.Pause
              else -> Icons.Rounded.PlayArrow
            },
            contentDescription = if (isPlaying) "Pause workout" else "Play workout",
          )
        }
        IconButton(
          onClick = {
            if (currentIndex < session.exercises.lastIndex) {
              currentIndex += 1
              isRestPhase = false
              isSessionDone = false
            }
          },
          enabled = currentIndex < session.exercises.lastIndex,
          modifier = Modifier.testTag("training_next_button"),
        ) {
          Icon(Icons.Rounded.SkipNext, contentDescription = "Next exercise")
        }
        IconButton(
          onClick = {
            isPlaying = false
            tts?.stop()
            currentIndex = 0
            isRestPhase = false
            isSessionDone = false
            secondsLeft = session.exercises.first().workSeconds
          },
          modifier = Modifier.testTag("training_reset_button"),
        ) {
          Icon(Icons.Rounded.Replay, contentDescription = "Restart session")
        }
      }

      // Live action row: Generate Visual + Log Workout
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onGenerateVisual(currentExercise.index) },
          enabled = currentVisual !is ExerciseVisualState.Loading,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("generate_current_visual_button"),
        ) {
          Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            if (currentVisual is ExerciseVisualState.Success) "Regenerate Visual" else "AI Form Visual",
            maxLines = 1,
          )
        }
        FilledTonalButton(
          onClick = onLogSession,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("log_training_workout_button"),
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Log Workout", maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun ExerciseStoryboardCard(
  exercise: TrainingExerciseFrame,
  visualState: ExerciseVisualState,
  onGenerateVisual: () -> Unit,
  onOpenErrorReporter: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.FitnessCenter,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text("${exercise.index + 1}. ${exercise.name}", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${exercise.targetMuscles} · ${exercise.setsRepsLabel} · ${exercise.workSeconds}s work / ${exercise.restSeconds}s rest",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (visualState is ExerciseVisualState.Success) {
        Image(
          bitmap = visualState.bitmap.asImageBitmap(),
          contentDescription = "AI illustration for ${exercise.name}",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp)),
        )
      } else if (visualState is ExerciseVisualState.Error) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = visualState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = onOpenErrorReporter) {
            Text("Report")
          }
        }
      }

      HorizontalDivider()

      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        exercise.formCues.forEach { cue ->
          Text("• $cue", style = MaterialTheme.typography.bodySmall)
        }
      }

      TextButton(
        onClick = onGenerateVisual,
        enabled = visualState !is ExerciseVisualState.Loading,
      ) {
        if (visualState is ExerciseVisualState.Loading) {
          CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Generating AI Form Visual…")
        } else {
          Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (visualState is ExerciseVisualState.Success) "Regenerate AI Visual" else "Generate AI Form Visual")
        }
      }
    }
  }
}
