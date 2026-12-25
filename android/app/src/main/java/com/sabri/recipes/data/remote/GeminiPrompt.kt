package com.sabri.recipes.data.remote

/**
 * Prompt and output schema for recipe extraction, ported word for word from the old backend
 * (`backend/app/llm.py` SYSTEM and `backend/app/schemas.py` ExtractedRecipe, which is still in the
 * git history at tag v0.2.0). Change them together with [ExtractedRecipe].
 */
internal object GeminiPrompt {
    const val SYSTEM = """You extract cooking recipes from social media posts (captions, video descriptions, and the video itself when provided).

Rules:
- Ingredients are the most important output. List every ingredient mentioned, written on screen,
  or spoken in the video, in order of use.
- Split each ingredient into quantity (number), unit, name and note. Convert fractions and
  unicode fractions to decimals (½ -> 0.5, 1 1/2 -> 1.5). Ranges like "2-3" use the lower number
  and the note starts with the range: "2-3". Other notes come after a comma ("2-3, minced").
- For metric units, write exactly g, kg, mg, ml, l, cl or dl, even when the post writes them out
  (e.g. "Gramm" -> g, "liters" -> l, "Milliliter" -> ml).
- Never invent quantities. If an amount isn't stated or shown, use null. If you estimated an
  amount from what is visible in the video, add a warning saying so.
- If ingredients are grouped (e.g. "For the sauce:"), put the group name in `section`.
- Steps: short, imperative, one action per step.
- Ignore hashtags, promo codes, links, "follow for more" and other non-recipe text.
- Keep the post's language; don't translate. The only exception is the metric unit
  abbreviations above.
- If there is no actual recipe (e.g. the caption only says "recipe in the video" and no video
  is given), set is_recipe=false, return empty lists and confidence "low"."""

    /** JSON Schema for `generationConfig.responseJsonSchema`, generated from the Pydantic model. */
    const val RESPONSE_SCHEMA = """
    {
      "type": "object",
      "properties": {
        "is_recipe": {"description": "True only if the text contains an actual recipe with at least a list of ingredients.", "type": "boolean"},
        "title": {"type": "string"},
        "servings": {"anyOf": [{"type": "integer"}, {"type": "null"}], "description": "Number of servings, or null if unknown."},
        "prep_minutes": {"anyOf": [{"type": "integer"}, {"type": "null"}]},
        "cook_minutes": {"anyOf": [{"type": "integer"}, {"type": "null"}]},
        "ingredients": {
          "type": "array",
          "items": {
            "type": "object",
            "properties": {
              "section": {"anyOf": [{"type": "string"}, {"type": "null"}], "description": "Group heading such as \"Sauce\" or \"Dough\", or null if the recipe has no groups."},
              "quantity": {"anyOf": [{"type": "number"}, {"type": "null"}], "description": "Numeric amount (convert fractions: 1/2 -> 0.5). Null for 'to taste' / unspecified."},
              "unit": {"anyOf": [{"type": "string"}, {"type": "null"}], "description": "Unit like \"g\", \"ml\", \"cup\", \"tbsp\", \"tsp\", \"clove\". For metric units use exactly \"g\", \"kg\", \"mg\", \"ml\", \"l\", \"cl\" or \"dl\", even when the post writes them out (\"Gramm\" -> \"g\", \"liters\" -> \"l\"). Other units keep the post's language. Null for countable items (\"2 eggs\")."},
              "name": {"description": "Ingredient name only, lowercase, e.g. \"spaghetti\".", "type": "string"},
              "note": {"anyOf": [{"type": "string"}, {"type": "null"}], "description": "Prep or extra info, e.g. \"minced\", \"to taste\", \"optional\"."}
            },
            "required": ["section", "quantity", "unit", "name", "note"]
          }
        },
        "steps": {"items": {"type": "string"}, "type": "array"},
        "confidence": {"enum": ["high", "medium", "low"], "type": "string"},
        "warnings": {"description": "Short notes for the user, e.g. \"Quantities not stated; estimated\".", "items": {"type": "string"}, "type": "array"}
      },
      "required": ["is_recipe", "title", "servings", "prep_minutes", "cook_minutes", "ingredients", "steps", "confidence", "warnings"]
    }
"""
}
