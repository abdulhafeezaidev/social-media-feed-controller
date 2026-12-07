package com.feedcontroller.classifier

import com.feedcontroller.core.model.ContentCategory

/**
 * Curated, transparent on-device weighted lexicon for the 7 MVP categories.
 * Weights reflect signal specificity (e.g., "kubernetes" = 3.0, "tech" = 1.8).
 */
object CategoryLexicon {

    val weightsByCategory: Map<ContentCategory, Map<String, Double>> = mapOf(
        ContentCategory.PROGRAMMING to mapOf(
            "kotlin" to 3.0, "java" to 2.6, "python" to 2.8, "javascript" to 2.8,
            "typescript" to 3.0, "rust" to 2.6, "golang" to 3.0, "cpp" to 2.8,
            "androiddev" to 3.2, "compose" to 2.4, "jetpack" to 2.8, "flutter" to 2.8,
            "react" to 2.4, "nextjs" to 2.8, "nodejs" to 2.8, "docker" to 2.8,
            "kubernetes" to 3.2, "git" to 2.2, "github" to 2.5, "linux" to 2.5,
            "coding" to 2.6, "programming" to 3.0, "developer" to 2.4, "software" to 2.2,
            "algorithm" to 2.8, "algorithms" to 2.8, "leetcode" to 3.0, "dsa" to 2.8,
            "backend" to 2.6, "frontend" to 2.6, "fullstack" to 2.8, "devops" to 2.8,
            "api" to 2.2, "sql" to 2.6, "database" to 2.5, "debugging" to 2.8,
            "system design" to 3.2, "clean architecture" to 3.2, "code" to 1.8,
            "software engineer" to 3.0, "webdev" to 2.8, "appdev" to 2.8,
        ),
        ContentCategory.TECHNOLOGY to mapOf(
            "ai" to 2.4, "artificial intelligence" to 3.2, "llm" to 3.0, "machine learning" to 3.2,
            "tech" to 2.0, "technology" to 2.5, "hardware" to 2.4, "gpu" to 2.6,
            "chip" to 2.2, "semiconductor" to 3.0, "robotics" to 2.8, "cybersecurity" to 3.0,
            "cloud" to 2.2, "smartphone" to 2.2, "android" to 2.2, "apple" to 1.8,
            "nvidia" to 2.5, "openai" to 2.6, "gemini" to 2.2, "claude" to 2.0,
            "gadget" to 2.2, "gadgets" to 2.2, "innovation" to 2.0, "wearable" to 2.4,
            "quantum computing" to 3.2, "open source" to 2.6, "technews" to 2.8,
        ),
        ContentCategory.EDUCATION to mapOf(
            "learn" to 1.8, "learning" to 2.0, "tutorial" to 2.6, "course" to 2.4,
            "study" to 2.2, "studytips" to 2.8, "university" to 2.2, "lecture" to 2.6,
            "explained" to 2.4, "howto" to 2.2, "how to" to 1.8, "guide" to 2.0,
            "education" to 2.8, "educational" to 2.8, "lesson" to 2.4, "exam" to 2.2,
            "knowledge" to 2.0, "history" to 2.2, "psychology" to 2.4, "philosophy" to 2.5,
            "book" to 1.8, "books" to 2.0, "reading" to 1.8, "productivity" to 2.2,
            "deep dive" to 2.4, "breakdown" to 2.0, "did you know" to 2.0,
        ),
        ContentCategory.PODCASTS to mapOf(
            "podcast" to 3.2, "podcasts" to 3.2, "episode" to 2.2, "interview" to 2.4,
            "clip" to 1.2, "podcastclip" to 3.2, "podcastclips" to 3.2, "host" to 1.6,
            "guest" to 1.8, "conversation" to 1.8, "full episode" to 3.0, "lexfridman" to 3.0,
            "huberman" to 2.8, "diaryofaceo" to 3.0, "joe rogan" to 2.6, "talkshow" to 2.4,
            "fireside" to 2.2, "q&a" to 2.0, "ama" to 2.0,
        ),
        ContentCategory.SCIENCE to mapOf(
            "science" to 3.0, "physics" to 3.0, "chemistry" to 3.0, "biology" to 3.0,
            "astronomy" to 3.0, "astrophysics" to 3.2, "space" to 2.2, "nasa" to 2.6,
            "quantum" to 2.8, "neuroscience" to 3.2, "genetics" to 3.0, "dna" to 2.6,
            "experiment" to 2.4, "research" to 2.4, "scientist" to 2.6, "mathematics" to 3.0,
            "math" to 2.6, "calculus" to 3.0, "evolution" to 2.5, "cosmos" to 2.6,
            "universe" to 2.2, "black hole" to 3.0, "relativity" to 3.0, "engineering" to 2.4,
        ),
        ContentCategory.BUSINESS to mapOf(
            "business" to 2.6, "startup" to 3.0, "startups" to 3.0, "founder" to 2.8,
            "entrepreneur" to 2.8, "entrepreneurship" to 3.0, "finance" to 2.6, "investing" to 2.8,
            "stocks" to 2.6, "marketing" to 2.5, "sales" to 2.4, "strategy" to 2.2,
            "economics" to 2.8, "economy" to 2.5, "vc" to 2.4, "saas" to 3.0,
            "revenue" to 2.6, "leadership" to 2.4, "management" to 2.2, "career" to 2.2,
            "bootstrapping" to 3.0, "ycombinator" to 3.0, "product management" to 3.0,
        ),
        ContentCategory.ENTERTAINMENT to mapOf(
            "meme" to 3.0, "memes" to 3.0, "funny" to 2.6, "comedy" to 2.8,
            "prank" to 3.0, "pranks" to 3.0, "dance" to 2.6, "dancing" to 2.6,
            "celebrity" to 2.8, "gossip" to 3.0, "drama" to 2.6, "roast" to 2.4,
            "skit" to 2.6, "viral" to 1.8, "trending" to 1.6, "relatable" to 2.2,
            "lol" to 2.2, "lmao" to 2.6, "pov" to 2.0, "wait for it" to 2.4,
            "movie" to 2.0, "movies" to 2.2, "anime" to 2.4, "gaming" to 2.4,
            "netflix" to 2.4, "bollywood" to 2.6, "hollywood" to 2.4, "fashion" to 2.2,
            "outfit" to 2.4, "makeup" to 2.6, "vlog" to 2.0, "lip sync" to 3.0,
        ),
    )
}
