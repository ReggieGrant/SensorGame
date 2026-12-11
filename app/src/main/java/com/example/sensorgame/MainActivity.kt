package com.example.sensorgame

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
// class 1
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.Toast
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive


// fixed on screen size of the ball. not state - it never changes
private const val BALL_SIZE_DP = 60


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { // surface - themes background color
                Surface(modifier = Modifier.fillMaxSize()) {
                    SensorGameScreen()
                }
            }
        }
    }
}

@Composable
fun SensorGameScreen() {
    // LocalDensity converts dp -> px and px -> dp
    val density = LocalDensity.current
    val ballPx = with(density) { BALL_SIZE_DP.dp.toPx() }

    // ballX and ballY are the position of the ball
    var ballX by remember { mutableFloatStateOf(0f) }
    var ballY by remember { mutableFloatStateOf(0f) }

    // game area
    var areaWidthPx by remember { mutableFloatStateOf(0f) }
    var areaHeightPx by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var gpsText by remember { mutableStateOf("") }

    // class 1 - gyroscope
    // context = "this app, on this phone". We need it to ask Android for its sensor servive
    val context = LocalContext.current
    // SensorManager = Android's sensor service. remember {} = ask once, not every redraw
    val sensorManager =
        remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    // Ask the front desk for the gyroscope sensor. It answers null if this device has none
    val gyroscope = remember { sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }
    val hasGyroscope = gyroscope != null

    // The newest gyroscope numbers. The listener writes them; the game loop reads them
    val gyroX = remember { mutableFloatStateOf(0f) } // turning speed around X: forward/backwards
    val gyroY = remember { mutableFloatStateOf(0f) } // turning speed around Y: left/right

    // Pixels the ball moves per frame, for each unit of turning speed
    val baseSpeed = 5f

    // runs ine time when the screen first appears: warn if device has no sensor
    LaunchedEffect(Unit) {
        if (!hasGyroscope) Toast.makeText(
            context,
            "No gyroscope - use touch controls",
            Toast.LENGTH_SHORT
        ).show()
    }

    // one frame of movement. the game loop below calls this about 30 times a second
    fun moveBallWithGyro() {
        if (!hasGyroscope) return // don't move if no gyroscope: touch controls instead
        // Assignment 1:
        // 1. Update ballX using the left/right gyroscope reading and baseSpeed
        // 2. update ballY using the forward/back gyroscope reading and baseSpeed
        // 3. keep the ball on screen
    }

    // Turns the sensor ON while screen is visible and OFF when screen is not visible
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // android calls onSensorChanged() everytime the sensor has a new number
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Assingment 1:
                // 1. Check which sensor this event came from
                // 2. if it is the gyroscope, store its numbers so moveBallWithGyro() can use them
                // (shows which values[] index is which axis)

            }

            // required by SensorEventListener. we do not need it, so it stays empty
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        }
        // android tells it when the screen becomes visible (RESUME) or hidden (PAUSE): _= we fill the rulebook fun
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    // start listening to the sensor. ?.let skips this line if there is no gyroscope
                    gyroscope?.let {
                        sensorManager.registerListener(
                            listener,
                            it,
                            SensorManager.SENSOR_DELAY_UI
                        )
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    // stop listening , so the sensor does not keep sending numbers
                    sensorManager.unregisterListener(listener)
                }

                else -> {}

            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        //
        onDispose { // runs when this screen is gone for good: cleans everything
            sensorManager.unregisterListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // game loop: wake up every 33ms (30 times a sec) and move the ball
    // it stops by itself when the screen is gone
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(33L)
            moveBallWithGyro()
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned() { coords ->
                if (areaWidthPx == 0f) {
                    areaWidthPx = coords.size.width.toFloat()
                    areaHeightPx = coords.size.height.toFloat()
                    ballX = (areaWidthPx - ballPx) / 2f
                    ballY = (areaHeightPx - ballPx) / 2f

                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount -> // touch to drag: lets emulator move ball with cursor
                    change.consume()
                    ballX = (ballX + dragAmount.x).coerceIn(0f, areaWidthPx - ballPx)
                    ballY = (ballY + dragAmount.y).coerceIn(0f, areaHeightPx - ballPx)

                }
            }
    ) {
        // GPS text - top left corner
        Text(text = gpsText, modifier = Modifier
            .align(Alignment.TopStart)
            .padding(12.dp))

        // SCORE text - top right corner
        Text(text = "Score: $score", modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(12.dp))

        // The ball - a plain colored circle. offset{} moves the ball
        // only re-runs placement, not a full recomposition
        Box(
            modifier = Modifier
                .offset { IntOffset(ballX.roundToInt(), ballY.roundToInt()) }
                .size(BALL_SIZE_DP.dp)
                .background(Color.Blue, CircleShape)
        )

        // shake + GPS button - bottom center
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(all = 24.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(onClick = {}, enabled = false) {
                Text("Shake")
            }
            Button(onClick = {}, enabled = false) {
                Text("GPS + 10m")
            }
        }
    }
}
