package com.akshar.healthapp.data

/** One timed move. [side] is "Left side" / "Right side" for moves done on each side. */
data class StretchStep(val name: String, val seconds: Int, val cue: String, val side: String? = null)

data class StretchRoutine(val id: String, val name: String, val blurb: String, val steps: List<StretchStep>) {
    val totalSec: Int get() = steps.sumOf { it.seconds }
    val minutes: Int get() = (totalSec + 30) / 60
}

private fun one(name: String, sec: Int, cue: String) = listOf(StretchStep(name, sec, cue))
private fun both(name: String, secPerSide: Int, cue: String) =
    listOf(StretchStep(name, secPerSide, cue, "Left side"), StretchStep(name, secPerSide, cue, "Right side"))

/**
 * Starter routines, written for this app (no equipment, floor or standing). They are not copies of any video.
 * Each 10-minute routine is within 10 seconds of 10:00.
 */
object StretchRoutines {
    val morning = StretchRoutine("morning", "Morning mobility", "Wake the whole body up. Gentle, flowing, no equipment.",
        one("Neck circles", 30, "Slow circles, shoulders relaxed. Switch direction halfway.") +
        one("Shoulder and arm circles", 40, "Big slow circles forwards, then backwards.") +
        one("Cat-cow", 45, "On hands and knees. Arch and round your back with your breath.") +
        both("Thread the needle", 30, "From hands and knees, slide one arm under your chest and rest your shoulder down.") +
        both("World's greatest stretch", 35, "Deep lunge, inside elbow towards the floor, then open the chest to the ceiling.") +
        one("Deep squat hold", 45, "Heels down, chest tall, elbows pushing knees out. Hold a support if needed.") +
        one("90/90 hip switches", 60, "Sit with both knees bent to one side, then rotate to the other. Slow and smooth.") +
        one("Standing forward fold", 45, "Soft knees, let your head hang heavy.") +
        both("Half-kneeling hip flexor", 30, "Tuck your tailbone under and lean forward until you feel the front of the hip.") +
        one("Child's pose", 45, "Sit back onto your heels, arms long, breathe into your back.") +
        both("Lying spinal twist", 30, "On your back, drop both knees to one side, arms wide.") +
        one("Breathe and shake out", 30, "Stand up, shake out arms and legs, take slow deep breaths."))

    val fullBody = StretchRoutine("fullbody", "Beginner full body", "Head to toe, easy holds. Good after a workout or at the end of the day.",
        both("Neck side tilt", 20, "Ear towards shoulder, other shoulder down.") +
        one("Chest opener", 30, "Clasp hands behind your back, lift them gently, open the chest.") +
        both("Cross-body shoulder", 20, "Pull one arm across your chest with the other arm.") +
        both("Overhead triceps", 20, "Elbow up by your ear, hand down your back, press the elbow gently.") +
        both("Standing side bend", 20, "Reach one arm overhead and lean away. Keep both hips level.") +
        one("Standing forward fold", 45, "Soft knees, relax the neck.") +
        both("Standing quad stretch", 30, "Heel to bottom, knees together, stand tall. Hold a wall if needed.") +
        both("Calf stretch", 30, "Hands on a wall, one foot back with the heel down.") +
        both("Half-kneeling hip flexor", 40, "Back knee down, tuck the tailbone, lean forward.") +
        both("Figure-4 hip stretch", 40, "Lying down, ankle over opposite knee, pull the legs towards you.") +
        one("Butterfly", 45, "Seated, soles of the feet together, sit tall and lean forward slightly.") +
        one("Child's pose", 35, "Arms long, forehead down, breathe slowly."))

    val legsHips = StretchRoutine("legships", "Legs and hips", "Tight hips and hamstrings from sitting or lifting.",
        one("Standing forward fold", 45, "Soft knees, let the weight of your head pull you down.") +
        both("Seated hamstring", 35, "One leg straight, fold forward from the hips with a flat back.") +
        both("Half-kneeling hip flexor", 40, "Tuck the tailbone, squeeze the glute of the back leg.") +
        both("Low lunge with twist", 30, "Deep lunge, inside hand down, reach the other arm to the ceiling.") +
        one("Deep squat hold", 45, "Heels down, elbows pushing knees out, chest up.") +
        both("90/90 hip stretch", 40, "Front shin across, back shin out to the side. Sit tall, then lean forward.") +
        both("Pigeon pose", 40, "Front shin across, back leg straight behind. Fold forward over the front leg.") +
        one("Butterfly", 30, "Soles together, gentle forward lean.") +
        both("Standing quad stretch", 30, "Heel to bottom, knees together, stand tall.") +
        both("Calf stretch", 25, "Hands on a wall, back heel down, leg straight."))

    val upperBack = StretchRoutine("upperback", "Upper body and back", "Undo desk and phone posture: neck, shoulders, chest, spine.",
        both("Neck side tilt", 20, "Ear towards shoulder, other shoulder down.") +
        one("Chin tucks", 20, "Slide your head straight back, making a double chin. Release and repeat.") +
        one("Shoulder rolls", 30, "Big slow circles, lifting up, back and down.") +
        both("Cross-body shoulder", 25, "Pull one arm across your chest.") +
        both("Overhead triceps", 25, "Elbow up by your ear, press gently.") +
        one("Chest opener", 30, "Clasp hands behind your back and lift.") +
        both("Wrist and forearm", 35, "Arm straight, palm up, then palm down. Pull the fingers back gently.") +
        one("Cat-cow", 60, "On hands and knees. Arch and round with your breath.") +
        both("Thread the needle", 40, "Slide one arm under your chest, shoulder and ear to the floor.") +
        one("Cobra", 60, "Lie face down, hands under shoulders, gently lift the chest. Relax the neck.") +
        both("Seated twist", 30, "Sit tall, turn towards one side, hand on the opposite knee.") +
        one("Lying deep breathing", 60, "On your back, hands on your belly, slow breaths."))

    val quick = StretchRoutine("quick", "Quick 5 reset", "Five minutes for a busy day or a break from the desk.",
        one("Neck circles", 40, "Slow circles, switch direction halfway.") +
        one("Shoulder rolls", 30, "Big slow circles.") +
        one("Chest opener", 30, "Clasp hands behind you and lift.") +
        one("Cat-cow", 40, "On hands and knees, arch and round.") +
        one("Standing forward fold", 40, "Soft knees, relax the neck.") +
        both("Half-kneeling hip flexor", 30, "Tuck the tailbone, lean forward.") +
        one("Child's pose", 60, "Sit back onto your heels, arms long, breathe."))

    val all = listOf(morning, fullBody, legsHips, upperBack, quick)
}
