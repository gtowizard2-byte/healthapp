package com.akshar.healthapp.data

/** Starter data so the app is useful before anything is downloaded. Values per 100 g, typical UK figures. */
object Seed {
    private fun f(name: String, kcal: Double, p: Double, c: Double, fat: Double, serving: Double, label: String) =
        Food(id = "seed-" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-"), name = name,
            kcal100 = kcal, protein100 = p, carbs100 = c, fat100 = fat, servingGrams = serving, servingLabel = label)

    val foods = listOf(
        f("Egg, boiled", 143.0, 12.6, 0.7, 9.5, 50.0, "1 large egg"),
        f("Egg, fried", 196.0, 13.6, 0.8, 15.3, 55.0, "1 egg"),
        f("Scrambled eggs", 160.0, 11.0, 1.6, 12.0, 120.0, "2 eggs"),
        f("White bread", 250.0, 9.0, 47.0, 2.0, 40.0, "1 slice"),
        f("Wholemeal bread", 230.0, 10.0, 40.0, 3.0, 40.0, "1 slice"),
        f("Butter", 744.0, 0.6, 0.6, 82.0, 10.0, "1 portion"),
        f("Porridge oats, dry", 375.0, 11.0, 60.0, 8.0, 40.0, "1 bowl"),
        f("Milk, semi-skimmed", 47.0, 3.6, 4.8, 1.7, 200.0, "1 glass"),
        f("Greek yoghurt", 133.0, 5.7, 4.6, 10.0, 150.0, "1 pot"),
        f("Banana", 89.0, 1.1, 23.0, 0.3, 120.0, "1 medium"),
        f("Apple", 52.0, 0.3, 14.0, 0.2, 180.0, "1 medium"),
        f("Orange", 47.0, 0.9, 12.0, 0.1, 160.0, "1 medium"),
        f("Blueberries", 57.0, 0.7, 14.0, 0.3, 80.0, "1 handful"),
        f("Chicken breast, cooked", 165.0, 31.0, 0.0, 3.6, 150.0, "1 breast"),
        f("Beef mince, cooked", 250.0, 26.0, 0.0, 17.0, 125.0, "1 portion"),
        f("Salmon, cooked", 206.0, 22.0, 0.0, 13.0, 140.0, "1 fillet"),
        f("Tuna, tinned in water", 116.0, 26.0, 0.0, 1.0, 110.0, "1 tin"),
        f("White rice, cooked", 130.0, 2.7, 28.0, 0.3, 180.0, "1 portion"),
        f("Brown rice, cooked", 123.0, 2.7, 26.0, 1.0, 180.0, "1 portion"),
        f("Pasta, cooked", 158.0, 5.8, 31.0, 0.9, 200.0, "1 portion"),
        f("Potato, boiled", 87.0, 1.9, 20.0, 0.1, 200.0, "1 portion"),
        f("Chips, oven", 230.0, 3.5, 36.0, 8.0, 150.0, "1 portion"),
        f("Baked beans", 78.0, 4.7, 13.0, 0.4, 200.0, "half tin"),
        f("Broccoli, boiled", 35.0, 2.4, 7.2, 0.4, 80.0, "1 portion"),
        f("Mixed salad", 17.0, 1.2, 3.0, 0.2, 80.0, "1 bowl"),
        f("Avocado", 160.0, 2.0, 8.5, 15.0, 70.0, "half"),
        f("Cheddar cheese", 416.0, 25.0, 0.1, 35.0, 30.0, "1 slice"),
        f("Peanut butter", 588.0, 25.0, 20.0, 50.0, 15.0, "1 tbsp"),
        f("Almonds", 579.0, 21.0, 22.0, 50.0, 30.0, "1 handful"),
        f("Whey protein powder", 400.0, 78.0, 8.0, 6.0, 30.0, "1 scoop"),
        f("Olive oil", 884.0, 0.0, 0.0, 100.0, 10.0, "1 tbsp"),
        f("Chocolate, milk", 535.0, 7.7, 59.0, 30.0, 45.0, "1 bar"),
        f("Crisps", 536.0, 6.5, 53.0, 34.0, 25.0, "1 bag"),
        f("Pizza, cheese", 266.0, 11.0, 33.0, 10.0, 300.0, "half pizza"),
        f("Coffee, black", 2.0, 0.3, 0.0, 0.0, 250.0, "1 mug"),
        f("Latte", 54.0, 3.4, 5.0, 2.2, 350.0, "1 regular"),
        f("Orange juice", 45.0, 0.7, 10.0, 0.2, 200.0, "1 glass"),
        f("Beer, lager", 43.0, 0.5, 3.6, 0.0, 568.0, "1 pint"),
        f("Wine, red", 85.0, 0.1, 2.6, 0.0, 175.0, "1 glass"),
    )

    private fun e(name: String, muscle: String, equip: String) =
        Exercise(id = "seed-" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-"), name = name, muscle = muscle, equipment = equip)

    val exercises = listOf(
        e("Bench press", "Chest", "Barbell"), e("Incline bench press", "Chest", "Barbell"),
        e("Dumbbell bench press", "Chest", "Dumbbell"), e("Incline dumbbell press", "Chest", "Dumbbell"),
        e("Chest fly", "Chest", "Machine"), e("Cable crossover", "Chest", "Cable"), e("Push-up", "Chest", "Bodyweight"),
        e("Deadlift", "Back", "Barbell"), e("Barbell row", "Back", "Barbell"), e("Dumbbell row", "Back", "Dumbbell"),
        e("Lat pulldown", "Back", "Cable"), e("Seated cable row", "Back", "Cable"), e("Pull-up", "Back", "Bodyweight"),
        e("Chin-up", "Back", "Bodyweight"), e("T-bar row", "Back", "Machine"),
        e("Overhead press", "Shoulders", "Barbell"), e("Dumbbell shoulder press", "Shoulders", "Dumbbell"),
        e("Lateral raise", "Shoulders", "Dumbbell"), e("Rear delt fly", "Shoulders", "Dumbbell"), e("Face pull", "Shoulders", "Cable"),
        e("Barbell curl", "Biceps", "Barbell"), e("Dumbbell curl", "Biceps", "Dumbbell"), e("Hammer curl", "Biceps", "Dumbbell"),
        e("Cable curl", "Biceps", "Cable"),
        e("Tricep pushdown", "Triceps", "Cable"), e("Skull crusher", "Triceps", "Barbell"),
        e("Overhead tricep extension", "Triceps", "Dumbbell"), e("Dip", "Triceps", "Bodyweight"),
        e("Squat", "Legs", "Barbell"), e("Front squat", "Legs", "Barbell"), e("Leg press", "Legs", "Machine"),
        e("Romanian deadlift", "Legs", "Barbell"), e("Lunge", "Legs", "Dumbbell"), e("Bulgarian split squat", "Legs", "Dumbbell"),
        e("Leg extension", "Legs", "Machine"), e("Leg curl", "Legs", "Machine"), e("Calf raise", "Legs", "Machine"),
        e("Hip thrust", "Glutes", "Barbell"),
        e("Plank", "Core", "Bodyweight"), e("Crunch", "Core", "Bodyweight"), e("Hanging leg raise", "Core", "Bodyweight"),
        e("Cable crunch", "Core", "Cable"),
        e("Treadmill", "Cardio", "Machine"), e("Rowing machine", "Cardio", "Machine"), e("Exercise bike", "Cardio", "Machine"),
    )
}
