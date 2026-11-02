"""Data contracts shared by the LLM extractor and the HTTP API."""

from typing import Literal, Optional

from pydantic import BaseModel, Field


class Ingredient(BaseModel):
    section: Optional[str] = Field(
        description='Group heading such as "Sauce" or "Dough", or null if the recipe has no groups.'
    )
    quantity: Optional[float] = Field(
        description="Numeric amount (convert fractions: 1/2 -> 0.5). Null for 'to taste' / unspecified."
    )
    unit: Optional[str] = Field(
        description='Unit like "g", "ml", "cup", "tbsp", "tsp", "clove". Null for countable items ("2 eggs").'
    )
    name: str = Field(description='Ingredient name only, lowercase, e.g. "spaghetti".')
    note: Optional[str] = Field(description='Prep or extra info, e.g. "minced", "to taste", "optional".')


class ExtractedRecipe(BaseModel):
    """What the LLM returns."""

    is_recipe: bool = Field(
        description="True only if the text contains an actual recipe with at least a list of ingredients."
    )
    title: str
    servings: Optional[int] = Field(description="Number of servings, or null if unknown.")
    prep_minutes: Optional[int]
    cook_minutes: Optional[int]
    ingredients: list[Ingredient]
    steps: list[str]
    confidence: Literal["high", "medium", "low"]
    warnings: list[str] = Field(
        description='Short notes for the user, e.g. "Quantities not stated; estimated".'
    )


class Source(BaseModel):
    platform: Literal["youtube", "tiktok", "instagram", "other"]
    url: str
    author: Optional[str] = None
    thumbnail: Optional[str] = None


class ExtractRequest(BaseModel):
    url: str


class ExtractTextRequest(BaseModel):
    text: str = Field(min_length=10, max_length=20000)


class RecipeResponse(BaseModel):
    source: Optional[Source] = None
    title: str
    servings: Optional[int]
    prep_minutes: Optional[int]
    cook_minutes: Optional[int]
    ingredients: list[Ingredient]
    steps: list[str]
    confidence: Literal["high", "medium", "low"]
    warnings: list[str]
