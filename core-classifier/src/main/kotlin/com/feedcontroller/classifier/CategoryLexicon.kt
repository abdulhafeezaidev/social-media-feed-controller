package com.feedcontroller.classifier

import com.feedcontroller.core.model.ContentCategory

/**
 * Curated, high-precision on-device lexicon for all 17 categories.
 *
 * CRITICAL DESIGN RULE:
 * Generic platform/virality words (#viral, #trending, #fyp, #shorts, #reels, pov,
 * wait for it, relatable) are explicitly placed in STOP_WORDS and NEVER mapped to
 * any category, preventing false-positive skips on educational/tech videos.
 */
object CategoryLexicon {

    val STOP_WORDS: Set<String> = setOf(
        "viral", "trending", "trendingnow", "viralvideo", "fyp", "foryou", "foryoupage",
        "shorts", "short", "ytshorts", "youtubeshorts", "reels", "reel", "instareels",
        "fbreels", "explore", "explorepage", "pov", "wait for it", "relatable",
        "subscribe", "follow", "like", "share", "comment", "video", "clip", "clips",
        "insta", "instagram", "youtube", "facebook", "tiktok", "watch", "part", "new",
    )

    val weightsByCategory: Map<ContentCategory, Map<String, Double>> = mapOf(
        ContentCategory.PROGRAMMING to mapOf(
            "kotlin" to 3.2, "java" to 2.6, "python" to 3.0, "javascript" to 3.0,
            "typescript" to 3.2, "rust" to 2.6, "golang" to 3.0, "cpp" to 2.8, "csharp" to 3.0,
            "androiddev" to 3.4, "compose" to 2.4, "jetpack" to 2.8, "flutter" to 3.0,
            "react" to 2.4, "nextjs" to 3.0, "nodejs" to 3.0, "docker" to 3.0,
            "kubernetes" to 3.4, "git" to 2.2, "github" to 2.6, "linux" to 2.6,
            "coding" to 2.8, "programming" to 3.2, "programmer" to 3.0, "developer" to 2.6,
            "software" to 2.2, "algorithm" to 3.0, "algorithms" to 3.0, "leetcode" to 3.2,
            "dsa" to 3.0, "backend" to 2.8, "frontend" to 2.8, "fullstack" to 3.0,
            "devops" to 3.0, "api" to 2.2, "sql" to 2.8, "database" to 2.6, "debugging" to 3.0,
            "system design" to 3.4, "clean architecture" to 3.4, "software engineer" to 3.2,
            "webdev" to 3.0, "appdev" to 3.0, "coder" to 2.6, "vscode" to 2.8, "compiler" to 2.8,
        ),
        ContentCategory.TECHNOLOGY to mapOf(
            "ai" to 2.5, "artificial intelligence" to 3.4, "llm" to 3.2, "machine learning" to 3.4,
            "deep learning" to 3.2, "neural network" to 3.2, "tech" to 2.2, "technology" to 2.6,
            "hardware" to 2.6, "gpu" to 2.8, "cpu" to 2.6, "semiconductor" to 3.2,
            "robotics" to 3.0, "robot" to 2.4, "cybersecurity" to 3.2, "hacking" to 2.4,
            "cloud" to 2.2, "smartphone" to 2.4, "android" to 2.4, "iphone" to 2.2,
            "nvidia" to 2.8, "openai" to 2.8, "chatgpt" to 2.8, "gemini" to 2.2, "claude" to 2.2,
            "gadget" to 2.4, "gadgets" to 2.4, "innovation" to 2.0, "wearable" to 2.6,
            "quantum computing" to 3.4, "open source" to 2.8, "technews" to 3.0, "techtips" to 2.8,
            "automation" to 2.6, "laptop" to 2.2, "macbook" to 2.4, "samsung" to 2.0,
        ),
        ContentCategory.EDUCATION to mapOf(
            "learn" to 1.8, "learning" to 2.2, "tutorial" to 2.8, "course" to 2.6,
            "study" to 2.4, "studytips" to 3.0, "university" to 2.4, "lecture" to 2.8,
            "explained" to 2.6, "howto" to 2.2, "how to" to 1.8, "guide" to 2.0,
            "education" to 3.0, "educational" to 3.0, "lesson" to 2.4, "exam" to 2.4,
            "knowledge" to 2.2, "psychology" to 2.6, "philosophy" to 2.6, "english" to 2.2,
            "vocabulary" to 2.8, "grammar" to 2.8, "book" to 1.8, "books" to 2.2,
            "reading" to 1.8, "deep dive" to 2.4, "breakdown" to 2.0, "did you know" to 2.2,
            "facts" to 2.0, "teacher" to 2.2, "student" to 2.0, "college" to 2.0,
        ),
        ContentCategory.SCIENCE to mapOf(
            "science" to 3.2, "physics" to 3.2, "chemistry" to 3.2, "biology" to 3.2,
            "astronomy" to 3.2, "astrophysics" to 3.4, "space" to 2.4, "nasa" to 2.8,
            "spacex" to 2.8, "quantum" to 3.0, "neuroscience" to 3.4, "genetics" to 3.2,
            "dna" to 2.8, "experiment" to 2.6, "research" to 2.6, "scientist" to 2.8,
            "mathematics" to 3.2, "math" to 2.8, "calculus" to 3.2, "evolution" to 2.6,
            "cosmos" to 2.8, "universe" to 2.4, "black hole" to 3.2, "relativity" to 3.2,
            "engineering" to 2.6, "rocket" to 2.4, "atom" to 2.6, "gravity" to 2.6,
        ),
        ContentCategory.BUSINESS to mapOf(
            "business" to 2.8, "startup" to 3.2, "startups" to 3.2, "founder" to 3.0,
            "entrepreneur" to 3.0, "entrepreneurship" to 3.2, "finance" to 2.8, "investing" to 3.0,
            "stocks" to 2.8, "marketing" to 2.6, "sales" to 2.4, "strategy" to 2.2,
            "economics" to 3.0, "economy" to 2.6, "vc" to 2.6, "saas" to 3.2,
            "revenue" to 2.8, "leadership" to 2.6, "management" to 2.2, "career" to 2.4,
            "bootstrapping" to 3.2, "ycombinator" to 3.2, "product management" to 3.2,
            "freelancing" to 2.8, "income" to 2.4, "wealth" to 2.4, "money" to 1.8, "ceo" to 2.4,
        ),
        ContentCategory.PODCASTS to mapOf(
            "podcast" to 3.4, "podcasts" to 3.4, "episode" to 2.2, "interview" to 2.6,
            "podcastclip" to 3.4, "podcastclips" to 3.4, "host" to 1.6, "guest" to 1.8,
            "conversation" to 1.8, "full episode" to 3.2, "lexfridman" to 3.2,
            "huberman" to 3.0, "diaryofaceo" to 3.2, "joe rogan" to 2.8, "talkshow" to 2.6,
            "fireside" to 2.4, "ama" to 2.0,
        ),
        ContentCategory.SELF_IMPROVEMENT to mapOf(
            "motivation" to 2.6, "motivational" to 2.8, "discipline" to 3.0, "mindset" to 3.0,
            "habits" to 3.0, "habit" to 2.6, "productivity" to 3.0, "focus" to 2.4,
            "selfimprovement" to 3.4, "self improvement" to 3.4, "growth" to 2.2, "goals" to 2.4,
            "routine" to 2.4, "morning routine" to 3.0, "stoicism" to 3.2, "stoic" to 3.0,
            "success" to 2.2, "atomic habits" to 3.4, "journaling" to 2.8, "dopamine" to 2.8,
            "procrastination" to 3.0, "time management" to 3.2, "consistency" to 2.6,
        ),
        ContentCategory.HEALTH_FITNESS to mapOf(
            "fitness" to 3.0, "gym" to 2.8, "workout" to 3.0, "exercise" to 2.8,
            "health" to 2.6, "nutrition" to 3.0, "protein" to 2.8, "diet" to 2.6,
            "calisthenics" to 3.2, "bodybuilding" to 3.0, "cardio" to 2.8, "running" to 2.4,
            "marathon" to 2.8, "muscle" to 2.6, "fatloss" to 3.0, "weightloss" to 3.0,
            "sleep" to 2.2, "medicine" to 2.8, "doctor" to 2.4, "medical" to 2.6,
            "stretching" to 2.6, "yoga" to 2.8, "pushups" to 2.8, "squats" to 2.8,
        ),
        ContentCategory.RELIGION_SPIRITUALITY to mapOf(
            "islam" to 3.2, "islamic" to 3.2, "quran" to 3.4, "hadith" to 3.4,
            "sunnah" to 3.4, "allah" to 3.2, "prophet" to 3.0, "muhammad" to 3.0,
            "seerah" to 3.4, "deen" to 3.2, "namaz" to 3.2, "salah" to 3.2,
            "dua" to 3.0, "ramadan" to 3.2, "bayan" to 3.2, "mufti" to 3.2,
            "maulana" to 3.2, "sheikh" to 2.8, "tafseer" to 3.4, "reminders" to 2.2,
            "islamicreminder" to 3.4, "spirituality" to 3.0, "faith" to 2.6, "prayer" to 2.6,
            "bible" to 3.0, "gospel" to 3.0, "meditation" to 2.6,
        ),
        ContentCategory.HISTORY_NEWS to mapOf(
            "history" to 3.0, "historical" to 3.0, "geopolitics" to 3.4, "politics" to 2.8,
            "news" to 2.8, "breaking" to 2.4, "worldnews" to 3.2, "war" to 2.4,
            "empire" to 2.8, "ancient" to 2.6, "civilization" to 3.0, "documentary" to 3.0,
            "biography" to 2.8, "ww2" to 3.0, "ottoman" to 3.0, "mughal" to 3.0,
            "pakistan" to 2.0, "palestine" to 2.6, "journalism" to 3.0, "current affairs" to 3.2,
        ),
        ContentCategory.DESIGN_CREATIVITY to mapOf(
            "design" to 2.8, "uiux" to 3.4, "ux" to 3.0, "ui" to 2.4, "figma" to 3.4,
            "photoshop" to 3.2, "illustrator" to 3.2, "blender" to 3.2, "3d" to 2.4,
            "animation" to 2.6, "typography" to 3.2, "branding" to 2.8, "architecture" to 2.6,
            "photography" to 3.0, "videography" to 3.0, "editing" to 2.4, "premiere" to 2.8,
            "aftereffects" to 3.2, "art" to 2.4, "drawing" to 2.8, "sketch" to 2.6,
        ),
        ContentCategory.SPORTS to mapOf(
            "cricket" to 3.2, "football" to 3.2, "soccer" to 3.2, "basketball" to 3.2,
            "nba" to 3.2, "fifa" to 3.0, "psl" to 3.2, "ipl" to 3.2, "icc" to 3.0,
            "babar" to 2.6, "kohli" to 2.8, "ronaldo" to 3.0, "messi" to 3.0,
            "ufc" to 3.2, "mma" to 3.2, "boxing" to 3.0, "tennis" to 3.0, "f1" to 3.0,
            "formula1" to 3.2, "athlete" to 2.8, "sports" to 3.0, "match" to 2.2, "goal" to 2.0,
        ),

        // --- Entertainment / Distraction Categories (high-precision signals only!) ---
        ContentCategory.MEMES_COMEDY to mapOf(
            "meme" to 3.2, "memes" to 3.2, "funny" to 2.8, "comedy" to 3.0,
            "prank" to 3.4, "pranks" to 3.4, "roast" to 2.6, "skit" to 3.0,
            "standup" to 3.0, "joke" to 2.8, "jokes" to 2.8, "hilarious" to 2.8,
            "lmao" to 2.8, "rofl" to 3.0, "shitpost" to 3.4, "dankmemes" to 3.4,
            "funnymemes" to 3.4, "laugh" to 2.4, "blooper" to 2.8, "fail" to 2.2,
            "troll" to 2.6, "sarcasm" to 2.6, "parody" to 2.8, "mazak" to 3.0,
        ),
        ContentCategory.DANCE_TRENDS to mapOf(
            "dance" to 3.2, "dancing" to 3.2, "dancer" to 3.2, "choreography" to 3.4,
            "lipsync" to 3.4, "lip sync" to 3.4, "dancechallenge" to 3.4, "tiktokdance" to 3.4,
            "twerk" to 3.4, "bellydance" to 3.4, "shuffle" to 2.6, "kpopdance" to 3.4,
            "mujra" to 3.4, "bhangra" to 3.0,
        ),
        ContentCategory.GOSSIP_DRAMA to mapOf(
            "celebrity" to 3.0, "gossip" to 3.4, "drama" to 2.8, "scandal" to 3.2,
            "paparazzi" to 3.4, "rumor" to 3.0, "rumors" to 3.0, "breakup" to 3.0,
            "beef" to 2.4, "tea" to 2.0, "spilling tea" to 3.4, "kardashian" to 3.4,
            "biggboss" to 3.4, "realitytv" to 3.2, "showbiz" to 3.2, "bollywoodgossip" to 3.4,
        ),
        ContentCategory.MOVIES_GAMING to mapOf(
            "movie" to 2.6, "movies" to 2.8, "cinema" to 2.8, "trailer" to 2.8,
            "netflix" to 2.8, "bollywood" to 3.0, "hollywood" to 2.8, "kdrama" to 3.2,
            "anime" to 3.2, "manga" to 3.2, "naruto" to 3.2, "onepiece" to 3.2,
            "gaming" to 3.2, "gamer" to 3.2, "gameplay" to 3.2, "pubg" to 3.4,
            "valorant" to 3.4, "minecraft" to 3.2, "fortnite" to 3.4, "gta" to 3.2,
            "freefire" to 3.4, "esports" to 3.2, "ps5" to 3.0, "xbox" to 3.0,
        ),
        ContentCategory.FASHION_LIFESTYLE to mapOf(
            "fashion" to 3.0, "outfit" to 3.0, "ootd" to 3.4, "makeup" to 3.2,
            "skincare" to 3.0, "grwm" to 3.4, "haul" to 3.0, "unboxing" to 2.6,
            "luxury" to 2.6, "streetwear" to 3.0, "beauty" to 2.8, "hairstyle" to 3.0,
            "aesthetic" to 2.4, "shopping" to 2.6, "jewelry" to 2.8, "perfume" to 2.8,
            "vlog" to 2.6, "dailyvlog" to 3.0, "minivlog" to 3.0,
        ),
    )
}
