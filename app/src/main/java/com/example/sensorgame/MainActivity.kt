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
// Class 2
import androidx.compose.foundation.Image
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import kotlin.math.sqrt
import kotlin.random.Random
// Class 3
import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.launch
// Class 4
import androidx.compose.material3.AlertDialog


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
    var ballX by remember { mutableFloatStateOf(0f) } // 0.0f is the starting position
    var ballY by remember { mutableFloatStateOf(0f) } // 0 is the starting position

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

    // Accelerometer, color, stars
    val accelerometer = remember { sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    var lastShakeTime by remember { mutableLongStateOf(0L) } // when the last shake happened in ms
    val shakeThreshold = 12f // how hard a shake must be in m/s^2 above gravity
    val shakeCooldownMs = 1500L // wait 1.5 seconds after last shake

    // Ball color = as a list
    var colorIndex by remember { mutableIntStateOf(0) }
    val ballColors = remember { listOf(Color.Blue, Color.Red, Color.Green, Color.Yellow) }

    // Stars : List of position. Add a position = star spawns; Remove it = star disappears
    val starPx = with(density) { 32.dp.toPx() } // star size in px
    val starCount = 6
    val stars = remember { mutableStateListOf<Offset>() }

    // class 3 gps - google's location helper. it picks GPS, Wi-Fi or cell towers to get location
    val fusedLocation = remember { LocationServices.getFusedLocationProviderClient(context) }
    var lastLocation by remember { mutableStateOf<Location?>(null) } // the last position we rewarded from
    val rewardDistanceM = 10f // walk this many meters to get a point
    val scope = rememberCoroutineScope() // lets a button start a timer
    var gpsButtonEnabled by remember { mutableStateOf(true) } // GPS button grays for 5 seconds


    // Class 4: score and win
    var gameOver by remember { mutableStateOf(false) }
    var showWinDialog by remember { mutableStateOf(false) }
    val winScore = 100


    // one frame of movement. the game loop below calls this about 30 times a second
    fun moveBallWithGyro() {
        if (!hasGyroscope || gameOver) return // don't move if no gyroscope: touch controls instead
        // Assignment 1:
        // 1. Update ballX using the left/right gyroscope reading and baseSpeed
        // (ball X + gyro y * ).coerceIn(0f, areaWidthPx - ballPx)
        // 2. update ballY using the forward/back gyroscope reading and baseSpeed
        // 3. keep the ball on screen
        ballX = (ballX + gyroY.floatValue * baseSpeed).coerceIn(0f, areaWidthPx - ballPx)
        ballY = (ballY + gyroX.floatValue * baseSpeed).coerceIn(0f, areaHeightPx - ballPx)
    }

    // ends the game once the score reaches winScore
    fun checkWin() {
        if (gameOver) return
        // Final Report - Assignment 4
        // - Score still below winScore? Stop here (return) - there is nothing to do yet.
        // - Otherwise the player has won: lock the game, so nothing moves or scores anymore (gameOver).
        // - Then ask for the win pop-up (showWinDialog). The pop-up code is already at the bottom of the file.
        if (score < winScore) return
        gameOver = true
        showWinDialog = true
    }

    // every action that earns points calls this one function
    fun addScore(points: Int) {
        if (gameOver) return
        score += points // add points to the score
        checkWin() // did the player win?
    }

    // Accelerometer:  runs when a shake is detected by the accelerometer or shake button
    // Next color
    fun onShakeDetected() {
        // Next color. %ballColors.size - wraps 5 back to 0, never run off of the list
        colorIndex = (colorIndex + 1) % ballColors.size
        Toast.makeText(context, "Ball color changed!", Toast.LENGTH_SHORT).show()
        addScore(2)
    }

    // Put starCount stars at random positions, keeping clear of the buttons
    fun spawnStars() {
        stars.clear()
        val bottomMarginPx = with(density) { 120.dp.toPx() }
        val safeHeight = (areaHeightPx - bottomMarginPx).coerceAtLeast(starPx * 2)
        while (stars.size < starCount) {
            val x =
                Random.nextFloat() * (areaWidthPx - starPx) //nextFloat() = random number from 0 to 1
            val y = Random.nextFloat() * (areaHeightPx - starPx)
            // Skip spots under the ball, so no star is collected the moment it appears
            val touchesBall =
                x < ballX + ballPx && x + starPx > ballX && y < ballY + ballPx && y + starPx > ballY
            if (!touchesBall) stars.add(Offset(x, y))
        }
    }

    // every frame: did the ball touch a star?
    fun checkStarCollisions() {
        if (gameOver) return
        val ballRight = ballX + ballPx
        val ballBottom = ballY + ballPx
        val collected = mutableListOf<Offset>()
        for (star in stars) {
            if (ballX < star.x + starPx && ballRight > star.x && ballY < star.y + starPx && ballBottom > star.y) {
                collected.add(star) // remember it; we remove after the loop, not during
            }
        }
        for (star in collected) {
            stars.remove(star)
            addScore(10)
        }
        if (stars.isEmpty()) spawnStars() // all collected: new set of stars
    }

    // Play Again: put everything back to 0
    fun restartGame() {
        score = 0
        gameOver = false
        colorIndex = 0
        gyroX.floatValue = 0f
        gyroY.floatValue = 0f
        ballX = (areaWidthPx - ballPx) / 2f
        ballY = (areaHeightPx - ballPx) / 2f
        spawnStars()
    }

    // Runs every time a new GPS reading is available
    fun onNewLocation(location: Location) {
        // show the position on screen. 5 decimal places
        gpsText =
            "Lat: ${"%.5f".format(location.latitude)}, Lon: ${"%.5f".format(location.longitude)}"
        // Assignment 3:
        // - Very first position ever (lastLocation is still null)? Just store it, no reward yet.
        // - Otherwise, find how many meters the player moved from lastLocation to location.
        //   A Location can measure its distance to another Location
        // - Moved at least rewardDistanceM? Store location as the new starting point, and show
        // dist >= rewardDis
        // a Toast with the distance in whole meters
        // - shows a pattern that handles both cases: ?.let { } ?: run { }
        lastLocation?.let { previous ->
            val dist = previous.distanceTo(location)
            if (dist >= rewardDistanceM) {
                lastLocation = location
                score += 10
                Toast.makeText(context, "You moved ${dist.roundToInt()} meters", Toast.LENGTH_SHORT)
                    .show()
                addScore(5)
            }
        } ?: run {
            lastLocation = location
        }
    }

    // The GPS listener: google calls this every time a new location is available
    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { onNewLocation(it) }
            }
        }
    }

    // true if the user allowed precise OR approximate location
    fun hasLocationPermission(): Boolean {
        val fine =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun startLocationUpdates() {
        if (!hasLocationPermission()) return                  // a new position ping every 2 seconds
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L) // never more than 1 second
            .build()
        try {
            fusedLocation.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            gpsText = "Location unavailable" // permission not granted
        }
    }

    // the permission pop-up
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) startLocationUpdates() else gpsText =
            "Location Permission Denied"
    }
    // on first launch: ask for location if we don't have it already
    LaunchedEffect(Unit) {
        if (!hasLocationPermission()) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }


    // Turns the sensor ON while screen is visible and OFF when screen is not visible
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // android calls onSensorChanged() everytime the sensor has a new number
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Assignment 1:
                // 1.WHEN Check which sensor this event came from
                // 2. if it is the gyroscope, store its numbers so moveBallWithGyro() can use them
                // (shows which values[] index is which axis) x=0, y=1
                when (event.sensor.type) {
                    Sensor.TYPE_GYROSCOPE -> {
                        gyroX.floatValue = event.values[0]
                        gyroY.floatValue = event.values[1]
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        val ax = event.values[0] // pushes left/right
                        val ay = event.values[1] // pushes up/down
                        val az = event.values[2] // pushes forward/backwards
                        // Total push in any direction, minus the pull of gravity
                        val net =
                            sqrt(ax * ax + ay * ay + az * az) - SensorManager.GRAVITY_EARTH
                        val now = System.currentTimeMillis()
                        // Hard enough AND nit too soon after the last shake?
                        if (net > shakeThreshold && now - lastShakeTime > shakeCooldownMs) {
                            lastShakeTime = now
                            onShakeDetected()
                        }
                    }
                }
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
                    accelerometer?.let {
                        sensorManager.registerListener(
                            listener,
                            it,
                            SensorManager.SENSOR_DELAY_UI
                        )
                        startLocationUpdates() // GPS on too (does nothing until location is allowed)
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    // stop listening , so the sensor does not keep sending numbers
                    sensorManager.unregisterListener(listener)
                    fusedLocation.removeLocationUpdates(locationCallback) // turn GPS off
                }

                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        //
        onDispose { // runs when this screen is gone for good: cleans everything
            sensorManager.unregisterListener(listener)
            fusedLocation.removeLocationUpdates { locationCallback }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // game loop: wake up every 33ms (30 times a sec) and move the ball
    // it stops by itself when the screen is gone
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(33L)
            moveBallWithGyro()
            checkStarCollisions() // did the ball touch a star this frame?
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
                    spawnStars() // place the first stars, now that we know the screen size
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
        Text(
            text = gpsText, modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        )

        // SCORE text - top right corner
        Text(
            text = "Score: $score", modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        )

        // The ball - a plain colored circle. offset{} moves the ball
        // only re-runs placement, not a full recomposition
        Box(
            modifier = Modifier
                .offset { IntOffset(ballX.roundToInt(), ballY.roundToInt()) }
                .size(BALL_SIZE_DP.dp)
                .background(ballColors[colorIndex], CircleShape)
        )

        // Draw one-star image at every position in the stars list
        stars.forEach { starPos ->
            Image(
                painter = painterResource(id = R.drawable.star_shape),
                contentDescription = null, // decorative only
                colorFilter = ColorFilter.tint(Color.Red), // yellow stars
                modifier = Modifier
                    .offset {
                        IntOffset(
                            starPos.x.roundToInt(),
                            starPos.y.roundToInt()
                        )
                    }
                    .size(32.dp)
            )
        }


        // shake + GPS button - bottom center
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(all = 24.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(onClick = { onShakeDetected() }, enabled = true) {
                Text("Shake")
            }
            // GPS Button: fakes walking about 11 m north, for emulators
            Button(onClick = {
                gpsButtonEnabled = false
                val base = Location("Test").apply { latitude = 34.0522; longitude = -118.2437 }
                // 0.0001 degrees north = 11m
                val current =
                    Location("Test").apply { latitude = 34.0523; longitude = -118.2437 }
                lastLocation = base
                onNewLocation(current)
                lastLocation = null // reset lastLocation
                scope.launch {
                    delay(5000L); gpsButtonEnabled = true
                } // after 5's turn on the button

            }, enabled = gpsButtonEnabled) {
                Text("GPS + 10m")
            }
        }
    }
    // The win pop up. On screen only while showWinDialog is true
    if (showWinDialog) {
        AlertDialog(onDismissRequest = {  },
            title = { Text("You Win!") },
            text = {Text("Final Score: $score")},
            confirmButton ={
                Button(onClick = {showWinDialog = false; restartGame() }) {
                    Text("Play Again")
                }
            }
        )
    }
}
