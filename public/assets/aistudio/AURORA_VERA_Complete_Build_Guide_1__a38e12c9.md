# AURORA VERA

## Visual Experience & Response Architecture

### Complete Engineering Build Guide, Algorithm Specification, Code Reference and Implementation Roadmap

**Document type:** Engineering build specification\
**Project:** AURORA Chat Application\
**System:** VERA --- Visual Experience & Response Architecture\
**Status:** Proposed implementation blueprint; not a claim that the
system is already implemented\
**Primary objective:** Build a provider-independent, adaptive,
evidence-aware visual response system for AURORA.

------------------------------------------------------------------------

# 0. Executive summary

VERA is the presentation intelligence layer between AURORA's
AI/provider/tool outputs and the chat interface. It decides:

1.  What the response contains.
2.  Which parts are ordinary text and which parts can benefit from
    visual presentation.
3.  Which visual components are appropriate.
4.  How selected components should be arranged.
5.  How citations and source evidence should be represented.
6.  How the result should adapt to mobile, tablet and desktop.
7.  How components should stream, update, recover from failures and
    remain interactive.
8.  How to validate the rendered response for correctness, usability,
    accessibility and performance.

VERA must be **provider-independent**. OpenAI, Anthropic, Google, Qwen,
AURORA models, search providers and connected tools should all be able
to supply data through a common normalized schema. The renderer must not
depend on a specific model's prose style or provider-specific response
format.

VERA is not a collection of hardcoded cards. It is a registry-driven
rendering system with explicit schemas, deterministic validation, layout
rules, evidence handling, streaming updates and measurable quality
gates.

## 0.1 Non-goals and boundaries

-   This guide does not reproduce ChatGPT's private source code or claim
    access to its internal component library.
-   Do not copy proprietary assets, private APIs or undocumented
    interfaces.
-   Do not fabricate citations, businesses, ratings, prices, maps,
    images or source URLs.
-   Do not render a visual merely because a keyword appears in the
    response.
-   Do not let model-generated HTML or JavaScript execute in the
    application.
-   Do not allow a model to authorize its own unsafe links, actions or
    data access.
-   Do not require a visual component when plain text is clearer.

## 0.2 Core design principles

-   Text-first when text is sufficient.
-   Visual when it materially improves comprehension or interaction.
-   Evidence-aware and provenance-preserving.
-   Incremental, stable and stream-friendly.
-   Responsive and mobile-first.
-   Accessible by default.
-   Safe by construction.
-   Provider-agnostic.
-   Extensible through a component registry.
-   Observable and testable.

------------------------------------------------------------------------

# 1. System overview

## 1.1 High-level pipeline

``` text
Provider / Model / Tool Outputs
             |
             v
       Input Adapters
             |
             v
    Unified Response Schema
             |
             v
    Segmentation & Parsing
             |
             v
   Intent + Semantic Analysis
             |
             v
   Evidence / Citation Engine
             |
             v
   Visual Opportunity Detector
             |
             v
    Component Candidate Ranker
             |
             v
     Conflict Resolution
             |
             v
      Layout Optimizer
             |
             v
       Style Resolver
             |
             v
   Interaction & Action Policy
             |
             v
      Validation / Security
             |
             v
   Incremental UI Renderer
             |
             v
      Post-render QA
             |
             v
     Telemetry / Feedback
```

## 1.2 Logical subsystems

  -----------------------------------------------------------------------
  Subsystem                           Responsibility
  ----------------------------------- -----------------------------------
  Input adapters                      Convert provider/tool responses
                                      into the common format

  Response parser                     Segment text, markdown, entities,
                                      claims, media and structured data

  Intent engine                       Classify the user's task and
                                      response purpose

  Semantic engine                     Identify entities, relationships
                                      and content meaning

  Evidence engine                     Associate claims with actual
                                      sources

  Opportunity detector                Decide where visual presentation
                                      adds value

  Component ranker                    Rank eligible visual component
                                      types

  Conflict resolver                   Remove duplication and incompatible
                                      combinations

  Layout engine                       Select and arrange layouts

  Style engine                        Resolve typography, spacing, color
                                      and shape

  Interaction engine                  Define valid links, controls and
                                      actions

  Validation engine                   Validate data, safety, URLs,
                                      provenance and component schemas

  Streaming engine                    Incrementally update response
                                      blocks

  Responsive engine                   Adapt to viewport and input mode

  QA engine                           Detect rendering defects and
                                      quality failures

  Telemetry engine                    Record non-sensitive performance
                                      and quality signals
  -----------------------------------------------------------------------

------------------------------------------------------------------------

# 2. Repository architecture

The following is a recommended structure. Adapt it to AURORA's existing
framework and naming conventions rather than replacing working
architecture unnecessarily.

``` text
src/
  vera/
    index.ts
    config/
      defaults.ts
      feature-flags.ts
      thresholds.ts

    contracts/
      response.ts
      segment.ts
      component.ts
      citation.ts
      layout.ts
      interaction.ts
      events.ts

    adapters/
      provider-adapter.ts
      openai-adapter.ts
      anthropic-adapter.ts
      google-adapter.ts
      generic-tool-adapter.ts
      search-adapter.ts
      file-adapter.ts

    parsing/
      segment-response.ts
      parse-markdown.ts
      extract-entities.ts
      extract-claims.ts
      normalize-content.ts

    intelligence/
      classify-intent.ts
      classify-content.ts
      detect-opportunities.ts
      score-opportunity.ts
      rank-components.ts
      resolve-conflicts.ts

    evidence/
      normalize-sources.ts
      match-claims.ts
      validate-citations.ts
      deduplicate-sources.ts
      citation-placement.ts

    registry/
      component-registry.ts
      component-types.ts
      register-builtins.ts

    layout/
      choose-layout.ts
      optimize-layout.ts
      responsive-rules.ts
      image-composition.ts
      layout-constraints.ts

    styling/
      resolve-theme.ts
      typography.ts
      spacing.ts
      surfaces.ts
      motion.ts
      style-tokens.ts

    interactions/
      build-interactions.ts
      action-policy.ts
      url-policy.ts
      interaction-state.ts

    streaming/
      stream-controller.ts
      block-reconciler.ts
      patch-response.ts
      stream-events.ts

    validation/
      validate-response.ts
      validate-component.ts
      validate-source.ts
      validate-url.ts
      validate-layout.ts
      validate-accessibility.ts

    rendering/
      ResponseRenderer.tsx
      SegmentRenderer.tsx
      ComponentRenderer.tsx
      CitationRenderer.tsx
      FallbackRenderer.tsx
      components/
        TextBlock.tsx
        HeroImage.tsx
        ImageGallery.tsx
        ImageCollage.tsx
        ImageCarousel.tsx
        BusinessCard.tsx
        ProductCard.tsx
        MapCard.tsx
        ChartCard.tsx
        DataTable.tsx
        NewsCard.tsx
        VideoCard.tsx
        AudioCard.tsx
        DocumentCard.tsx
        InteractiveCard.tsx

    quality/
      score-render.ts
      detect-overflow.ts
      detect-duplicates.ts
      report-defect.ts

    telemetry/
      events.ts
      metrics.ts
      privacy-filter.ts

    tests/
      unit/
      integration/
      fixtures/
      visual/
      accessibility/
      performance/

  components/
    chat/
    shared/
  app/
```

## 2.1 Architecture integration rule

Before adding files, inspect the existing repository and identify:

-   Framework and language.
-   Current chat message model.
-   Existing streaming implementation.
-   Existing markdown renderer.
-   Existing image and attachment components.
-   Existing search/source data contracts.
-   Existing map/chart providers.
-   Theme and design-token system.
-   Existing navigation and action handlers.
-   Current test and build commands.

Reuse existing components when they meet VERA contracts. Do not create
duplicate renderers for capabilities AURORA already has.

------------------------------------------------------------------------

# 3. Canonical response data model

Every provider adapter must produce a common response envelope. The UI
must consume this envelope rather than provider-specific raw payloads.

## 3.1 TypeScript contracts

``` ts
// src/vera/contracts/response.ts

export type ResponseStatus =
  | "streaming"
  | "complete"
  | "partial"
  | "failed";

export type ContentKind =
  | "text"
  | "image"
  | "gallery"
  | "business"
  | "product"
  | "place"
  | "map"
  | "chart"
  | "table"
  | "news"
  | "video"
  | "audio"
  | "document"
  | "citation"
  | "interactive"
  | "unknown";

export interface VERAResponse {
  id: string;
  schemaVersion: "1.0";
  status: ResponseStatus;
  provider?: string;
  model?: string;
  createdAt: string;
  updatedAt: string;
  segments: ResponseSegment[];
  sources: SourceRecord[];
  metadata: {
    locale?: string;
    requestId?: string;
    capabilityFlags?: string[];
  };
}

export interface ResponseSegment {
  id: string;
  order: number;
  kind: ContentKind;
  payload: unknown;
  sourceIds?: string[];
  status?: "pending" | "ready" | "failed";
  importance?: number;
}
```

## 3.2 Segment types

``` ts
// src/vera/contracts/segment.ts

export interface TextSegment {
  type: "text";
  markdown: string;
}

export interface ImageSegment {
  type: "image";
  imageUrl: string;
  alt: string;
  caption?: string;
  sourceId?: string;
  aspectRatio?: number;
}

export interface GallerySegment {
  type: "gallery";
  images: ImageSegment[];
  preferredLayout?: "grid" | "carousel" | "collage";
}

export interface EntitySegment {
  type: "entity";
  entityType: "business" | "product" | "place" | "person" | "organization";
  entityId: string;
  title: string;
  description?: string;
  sourceIds: string[];
}

export interface TableSegment {
  type: "table";
  columns: Array<{
    id: string;
    label: string;
    dataType?: "text" | "number" | "date" | "status";
  }>;
  rows: Array<Record<string, string | number | boolean | null>>;
}

export interface ChartSegment {
  type: "chart";
  chartType: "bar" | "line" | "pie" | "scatter" | "area";
  title?: string;
  xKey?: string;
  nameKey?: string;
  valueKey?: string;
  series: Array<{
    dataKey: string;
    label: string;
  }>;
  data: Array<Record<string, string | number>>;
  units?: string;
}
```

Use runtime validation (for example, Zod, Valibot or the validation
library already installed in the project). TypeScript types alone do not
validate untrusted runtime data.

## 3.3 Source and citation contracts

``` ts
// src/vera/contracts/citation.ts

export type SourceVerification =
  | "verified"
  | "unverified"
  | "unavailable";

export interface SourceRecord {
  id: string;
  title: string;
  url: string;
  publisher?: string;
  publishedAt?: string;
  accessedAt?: string;
  sourceType:
    | "web"
    | "file"
    | "business"
    | "product"
    | "image"
    | "tool"
    | "other";
  verification: SourceVerification;
  snippet?: string;
}

export interface ClaimRecord {
  id: string;
  text: string;
  sourceIds: string[];
  status: "supported" | "partially-supported" | "unsupported";
  confidence?: number;
}
```

Rules:

-   `sourceIds` must refer to existing source records.
-   A source's existence does not automatically prove every claim.
-   Do not label a source verified merely because a model supplied a
    URL.
-   A failed source lookup must remain unavailable or unverified.
-   Preserve source URLs as supplied by a trusted adapter; validate them
    before rendering.
-   Keep source attribution for images and media.
-   Do not invent publication dates, ratings or author names.

------------------------------------------------------------------------

# 4. Input adapter layer

## 4.1 Purpose

Different providers return different structures. Adapters convert those
structures into `VERAResponse`.

``` ts
// src/vera/adapters/provider-adapter.ts

export interface ProviderAdapter<TInput> {
  providerName: string;

  normalize(
    input: TInput,
    context?: AdapterContext
  ): Promise<VERAResponse>;
}

export interface AdapterContext {
  requestId?: string;
  locale?: string;
  receivedAt?: string;
}
```

## 4.2 Adapter requirements

Each adapter must:

1.  Preserve the provider's original text.
2.  Extract supported structured content.
3.  Preserve tool and source references.
4.  Avoid inventing missing fields.
5.  Assign stable IDs.
6.  Mark partial or streaming content accurately.
7.  Reject malformed or oversized payloads.
8.  Record provider identity as metadata, not as a rendering
    instruction.

Example:

``` ts
export function createTextResponse(
  id: string,
  markdown: string,
  provider?: string
): VERAResponse {
  const now = new Date().toISOString();

  return {
    id,
    schemaVersion: "1.0",
    status: "complete",
    provider,
    createdAt: now,
    updatedAt: now,
    segments: [{
      id: `${id}:text:0`,
      order: 0,
      kind: "text",
      payload: { markdown },
      status: "ready"
    }],
    sources: [],
    metadata: {}
  };
}
```

------------------------------------------------------------------------

# 5. Response segmentation and semantic understanding

## 5.1 Segmentation

The parser identifies:

-   Headings.
-   Paragraphs.
-   Lists.
-   Tables.
-   Code blocks.
-   Equations.
-   Images.
-   Links.
-   Citations.
-   Entities.
-   Structured data.
-   Interactive instructions.

Do not parse markdown with fragile regular expressions alone. Use the
markdown parser already used by the application, or a
standards-compliant parser.

``` ts
export interface ParsedBlock {
  id: string;
  kind: ContentKind;
  raw: string;
  order: number;
  metadata?: Record<string, unknown>;
}

export function segmentResponse(
  blocks: ParsedBlock[]
): ResponseSegment[] {
  return blocks.map((block, index) => ({
    id: block.id,
    order: index,
    kind: block.kind,
    payload: {
      raw: block.raw,
      ...block.metadata
    },
    status: "ready"
  }));
}
```

## 5.2 Intent classification

Suggested intent labels:

``` ts
export type UserIntent =
  | "explain"
  | "discover"
  | "compare"
  | "navigate"
  | "research"
  | "calculate"
  | "summarize"
  | "create"
  | "troubleshoot"
  | "recommend"
  | "monitor"
  | "transcribe"
  | "unknown";
```

Intent is a ranking signal, not a command to force a particular
component.

Example rules:

  Intent         Candidate visual types
  -------------- ---------------------------------------------
  Explain        Diagram, image, formula, timeline
  Discover       Gallery, entity cards, map
  Compare        Comparison table, product cards, charts
  Navigate       Map, route and directions
  Research       Citations, source previews, timeline, table
  Calculate      Formula, result summary, chart if useful
  Summarize      Text, key-point list, optional table
  Create         Generated media or document preview
  Troubleshoot   Steps, status cards, diagnostic table
  Recommend      Entity cards and comparison
  Monitor        Timeline, chart, status indicator

## 5.3 Semantic extraction

Extract entities and relationships only when supported by the response
or trusted tool data.

``` ts
export interface Entity {
  id: string;
  type: string;
  name: string;
  attributes: Record<string, unknown>;
  sourceIds: string[];
}

export interface Relationship {
  subjectId: string;
  predicate: string;
  objectId: string;
  sourceIds: string[];
}
```

Never use semantic extraction to manufacture factual details.

------------------------------------------------------------------------

# 6. Visual opportunity detection algorithm

## 6.1 Scoring model

For each candidate component, calculate a score from 0 to 1:

``` ts
export interface OpportunityFeatures {
  intentRelevance: number;
  contentComplexity: number;
  dataAvailability: number;
  interactionValue: number;
  evidenceAvailability: number;
  redundancyPenalty: number;
  renderingCost: number;
}

export interface OpportunityScore {
  score: number;
  eligible: boolean;
  reasons: string[];
}
```

Proposed formula:

``` ts
export function scoreOpportunity(
  f: OpportunityFeatures
): OpportunityScore {
  const weights = {
    intent: 0.25,
    complexity: 0.15,
    data: 0.20,
    interaction: 0.15,
    evidence: 0.15,
    redundancy: 0.07,
    cost: 0.03
  };

  const raw =
    f.intentRelevance * weights.intent +
    f.contentComplexity * weights.complexity +
    f.dataAvailability * weights.data +
    f.interactionValue * weights.interaction +
    f.evidenceAvailability * weights.evidence -
    f.redundancyPenalty * weights.redundancy -
    f.renderingCost * weights.cost;

  const score = Math.max(0, Math.min(1, raw));

  return {
    score,
    eligible: score >= 0.58 && f.dataAvailability >= 0.5,
    reasons: []
  };
}
```

The weights and threshold are initial tuning values, not scientifically
established constants. Tune them using test fixtures and observed
quality metrics.

## 6.2 Important eligibility gates

A component is not eligible unless:

-   Its required data exists.
-   Its data passes runtime validation.
-   Its source/provenance requirements are met.
-   The relevant capability is available.
-   It does not duplicate a clearer component.
-   It can be rendered safely.
-   It fits the current interaction permissions.

Example: a map request without coordinates, grounded addresses or a map
provider must not produce a fabricated map.

## 6.3 Opportunity detector

``` ts
export function detectVisualOpportunities(
  segments: ResponseSegment[],
  intent: UserIntent
) {
  return segments.flatMap(segment => {
    const candidates = inferCandidates(segment, intent);

    return candidates.map(candidate => ({
      segmentId: segment.id,
      componentType: candidate.type,
      features: candidate.features
    }));
  });
}
```

`inferCandidates` should use deterministic rules and validated data
first. An optional classifier may suggest candidates, but its output
must pass deterministic validation.

------------------------------------------------------------------------

# 7. Component registry and selection

## 7.1 Component definition

``` ts
// src/vera/contracts/component.ts

export interface ComponentDefinition {
  type: string;
  category: string;
  requiredFields: string[];
  optionalFields: string[];
  supportedLayouts: string[];
  supportedDevices: Array<"mobile" | "tablet" | "desktop">;
  fallbackType?: string;
  validate: (payload: unknown) => boolean;
  priority: number;
}
```

## 7.2 Registry

``` ts
// src/vera/registry/component-registry.ts

export class ComponentRegistry {
  private definitions = new Map<string, ComponentDefinition>();

  register(definition: ComponentDefinition) {
    if (this.definitions.has(definition.type)) {
      throw new Error(`Duplicate component: ${definition.type}`);
    }

    this.definitions.set(definition.type, definition);
  }

  get(type: string) {
    return this.definitions.get(type);
  }

  list() {
    return [...this.definitions.values()];
  }
}
```

## 7.3 Initial component families

  -----------------------------------------------------------------------
  Family                              Component types
  ----------------------------------- -----------------------------------
  Text                                Heading, paragraph, list, quote,
                                      code, math

  Images                              Hero, image, gallery, collage,
                                      carousel, comparison

  Business                            Business, restaurant, place,
                                      business comparison

  Geography                           Map, pins, route, multi-stop route

  Shopping                            Product, product gallery,
                                      comparison, price comparison

  News                                Article, news list, news timeline

  Data                                Bar, line, pie, scatter, area, KPI

  Tables                              Data table, comparison table,
                                      ranked table

  Citations                           Inline citation, source preview,
                                      source list, file citation

  Media                               Video, audio, transcription,
                                      generated media

  Documents                           PDF, document, spreadsheet,
                                      presentation, download

  Interactive                         Accordion, tabs, selection, slider,
                                      date picker, form

  Status                              Loading, progress, warning, error,
                                      empty state
  -----------------------------------------------------------------------

The catalogue is an extensible target. A component should be registered
only when its implementation and tests exist.

## 7.4 Ranking and selection

``` ts
export function rankComponents(
  candidates: Array<{
    type: string;
    score: number;
  }>,
  registry: ComponentRegistry
) {
  return candidates
    .filter(candidate => registry.get(candidate.type))
    .sort((a, b) => b.score - a.score);
}
```

Do not rank solely by popularity. Include data availability, task
relevance, redundancy, device suitability and rendering cost.

------------------------------------------------------------------------

# 8. Conflict resolution and deduplication

The conflict resolver prevents:

-   Duplicate images.
-   Repeated business listings.
-   Repeated citations.
-   Multiple charts presenting identical data.
-   Overlapping comparison tables.
-   Conflicting layout instructions.
-   Excessive cards that interrupt the conversation.

``` ts
export function resolveComponentConflicts<T extends {
  type: string;
  entityIds?: string[];
  dataFingerprint?: string;
  score: number;
}>(items: T[]): T[] {
  const seen = new Set<string>();
  const result: T[] = [];

  for (const item of [...items].sort((a, b) => b.score - a.score)) {
    const key = [
      item.type,
      [...(item.entityIds ?? [])].sort().join(","),
      item.dataFingerprint ?? ""
    ].join("|");

    if (seen.has(key)) continue;

    seen.add(key);
    result.push(item);
  }

  return result;
}
```

Real implementation should include family-specific compatibility rules.
For example, a source list may complement an article card, while two
identical source lists should not appear together.

------------------------------------------------------------------------

# 9. Layout optimization engine

## 9.1 Layout options

-   Full width.
-   Vertical stack.
-   Two-column.
-   Three-column.
-   Asymmetric hero collage.
-   Bento grid.
-   Horizontal carousel.
-   Text/media split.
-   Overlay.
-   Nested section.
-   Responsive table.
-   Map with related cards.

## 9.2 Layout input

``` ts
export interface LayoutContext {
  viewportWidth: number;
  viewportHeight: number;
  device: "mobile" | "tablet" | "desktop";
  orientation: "portrait" | "landscape";
  reducedMotion: boolean;
  contentDensity: "low" | "medium" | "high";
}

export interface LayoutCandidate {
  type: string;
  componentIds: string[];
  minWidth: number;
  preferredWidth: number;
  estimatedHeight: number;
  visualPriority: number;
}
```

## 9.3 Layout selection rules

  -----------------------------------------------------------------------
  Situation                           Preferred layout
  ----------------------------------- -----------------------------------
  One dominant image                  Hero

  Three related images                Hero + two stacked images, if
                                      dimensions permit

  Several independent images          Gallery or carousel

  Several comparable products         Comparison grid/table

  Several businesses                  Cards plus map where useful

  Dense numerical information         Table or chart

  Text with one supporting image      Text/media split

  Small mobile width                  Vertical stack or horizontal
                                      carousel

  Wide desktop viewport               Multi-column or asymmetric grid
  -----------------------------------------------------------------------

## 9.4 Layout scoring

``` ts
export function scoreLayout(
  candidate: LayoutCandidate,
  context: LayoutContext
): number {
  const widthFit = Math.max(
    0,
    1 - Math.abs(context.viewportWidth - candidate.preferredWidth) /
      Math.max(context.viewportWidth, candidate.preferredWidth)
  );

  const overflowRisk =
    candidate.minWidth > context.viewportWidth ? 1 : 0;

  return (
    0.40 * widthFit +
    0.35 * candidate.visualPriority +
    0.25 * (1 - overflowRisk)
  );
}
```

The production layout engine must also enforce actual grid constraints,
minimum touch target sizes, maximum image dimensions and text wrapping
rules.

## 9.5 Image composition rules

-   Use a large hero when one image is clearly primary.
-   Use asymmetric collage when one image is primary and two supporting
    images are available.
-   Use uniform grids for equally important images.
-   Use carousels for longer collections.
-   Preserve image aspect ratio unless cropping is intentional.
-   Use `object-fit: cover` only when the crop is acceptable.
-   Provide `object-position` where subject placement matters.
-   Provide meaningful alt text.
-   Keep image attribution available.
-   Avoid loading every gallery image at full resolution at once.

------------------------------------------------------------------------

# 10. Styling and design-token engine

## 10.1 Token model

``` ts
export interface VERATokens {
  colors: {
    text: string;
    mutedText: string;
    surface: string;
    elevatedSurface: string;
    border: string;
    accent: string;
    danger: string;
    success: string;
  };

  typography: {
    bodySize: string;
    smallSize: string;
    captionSize: string;
    headingSize: string;
    lineHeight: number;
  };

  spacing: {
    xs: string;
    sm: string;
    md: string;
    lg: string;
    xl: string;
  };

  radius: {
    small: string;
    medium: string;
    large: string;
  };
}
```

## 10.2 Styling requirements

-   Use the application's existing design system where possible.
-   Support light, dark and system themes.
-   Use semantic tokens instead of arbitrary colors scattered through
    components.
-   Maintain contrast and text legibility.
-   Keep typography hierarchy consistent.
-   Avoid decorative borders around every visual.
-   Use spacing to establish grouping.
-   Respect reduced-motion settings.
-   Avoid font-size changes that cause content reflow during streaming.
-   Allow component-specific styling within global constraints.

## 10.3 Typography hierarchy

  Token          Use
  -------------- ----------------------------------
  `heading-xl`   Response title where appropriate
  `heading-lg`   Major section heading
  `heading-md`   Subsection
  `body`         Main explanation
  `body-small`   Supporting details
  `caption`      Image captions and metadata
  `source`       Citation and publisher metadata
  `code`         Code and technical output

Use responsive CSS or the project's existing typography utility system.
Do not hardcode different values in every renderer.

------------------------------------------------------------------------

# 11. Citation and evidence engine

## 11.1 Pipeline

``` text
Source records
     |
     v
Normalize and validate
     |
     v
Extract factual claims
     |
     v
Associate claims with source IDs
     |
     v
Check source relevance
     |
     v
Deduplicate sources
     |
     v
Select citation placement
     |
     v
Render inline references
     |
     v
Render source previews / source list
```

## 11.2 Claim-to-source matching

``` ts
export function validateClaimSources(
  claims: ClaimRecord[],
  sources: SourceRecord[]
) {
  const sourceIds = new Set(sources.map(source => source.id));

  return claims.map(claim => {
    const validIds = claim.sourceIds.filter(id => sourceIds.has(id));

    return {
      ...claim,
      sourceIds: validIds,
      status: validIds.length
        ? claim.status
        : "unsupported"
    };
  });
}
```

This only verifies referential integrity. It does not prove that the
source supports the claim. Semantic relevance requires a separate
evidence assessment or trusted source-specific extraction.

## 11.3 Citation rendering rules

-   Put citations near supported claims.
-   Use multiple references when multiple sources materially support a
    claim.
-   Provide a source list for research-heavy responses.
-   Show publisher/title when available.
-   Preserve original destination URL.
-   Distinguish file, web, business, product and image sources.
-   Never turn an unverified URL into a verified citation.
-   Do not create citations for unsupported claims.
-   Keep citation markers keyboard-accessible.
-   Provide a fallback if the source preview cannot load.

## 11.4 Safe URL validation

``` ts
export function isAllowedSourceUrl(raw: string): boolean {
  try {
    const url = new URL(raw);

    return (
      url.protocol === "https:" ||
      url.protocol === "http:"
    );
  } catch {
    return false;
  }
}
```

For production, consider blocking dangerous schemes, local/private
network destinations and deceptive redirect patterns. Open external URLs
through the application's approved navigation handler. Do not embed
arbitrary third-party pages without an explicit sandbox and security
policy.

------------------------------------------------------------------------

# 12. Interaction engine

## 12.1 Supported interaction types

-   Open source.
-   Open entity details.
-   Open map/directions.
-   Select carousel item.
-   Expand/collapse content.
-   Switch tabs.
-   Sort or filter data.
-   Select a date.
-   Change a slider.
-   Copy supported content.
-   Download an approved file.
-   Play/pause supported media.
-   Submit a validated form.

## 12.2 Action contract

``` ts
export interface VERAAction {
  id: string;
  type:
    | "open-url"
    | "open-entity"
    | "expand"
    | "select"
    | "copy"
    | "download"
    | "media-control"
    | "submit";

  label: string;
  enabled: boolean;
  requiresConfirmation?: boolean;
  payload?: Record<string, unknown>;
}
```

## 12.3 Action security

-   Never execute model-generated JavaScript.
-   Never interpret arbitrary HTML as trusted application UI.
-   Validate action type against an allowlist.
-   Validate URLs before opening.
-   Validate download origin and file type.
-   Require confirmation for consequential actions.
-   Enforce authentication and authorization outside the renderer.
-   Never expose secrets or provider keys to client-side response
    payloads.
-   Treat tool outputs and retrieved web content as untrusted data.

------------------------------------------------------------------------

# 13. Streaming engine

## 13.1 Goals

-   Render text as soon as safely available.
-   Keep stable IDs for existing segments.
-   Update a pending card when required data arrives.
-   Avoid rerendering the entire message for every token.
-   Avoid duplicating components.
-   Keep citations attached to their correct claims.
-   Handle interrupted streams and retries.

## 13.2 Event model

``` ts
export type VERAStreamEvent =
  | {
      type: "response.started";
      responseId: string;
    }
  | {
      type: "segment.added";
      responseId: string;
      segment: ResponseSegment;
    }
  | {
      type: "segment.updated";
      responseId: string;
      segmentId: string;
      patch: Partial<ResponseSegment>;
    }
  | {
      type: "source.added";
      responseId: string;
      source: SourceRecord;
    }
  | {
      type: "response.completed";
      responseId: string;
    }
  | {
      type: "response.failed";
      responseId: string;
      message: string;
    };
```

## 13.3 Stream controller

``` ts
export class VERAStreamController {
  private segments = new Map<string, ResponseSegment>();

  add(segment: ResponseSegment) {
    this.segments.set(segment.id, segment);
  }

  update(
    id: string,
    patch: Partial<ResponseSegment>
  ) {
    const current = this.segments.get(id);
    if (!current) return;

    this.segments.set(id, {
      ...current,
      ...patch,
      id: current.id
    });
  }

  snapshot() {
    return [...this.segments.values()]
      .sort((a, b) => a.order - b.order);
  }
}
```

## 13.4 Streaming UI rules

-   Batch token updates to avoid excessive React renders.
-   Use stable React keys.
-   Keep incomplete markdown safe and readable.
-   Do not render incomplete interactive payloads.
-   Render a loading placeholder only when it communicates real pending
    work.
-   Replace placeholders without layout jumps where possible.
-   Keep finalization separate from stream completion.
-   If a tool fails, show a friendly fallback rather than raw internal
    exception text.

------------------------------------------------------------------------

# 14. Responsive engine

## 14.1 Breakpoint policy

Use the project's existing breakpoints if present. Example starting
values:

``` ts
export const VERA_BREAKPOINTS = {
  mobile: 0,
  tablet: 768,
  desktop: 1024,
  wide: 1440
};
```

These are starting points, not mandatory values.

## 14.2 Responsive rules

  Component         Mobile                   Tablet              Desktop
  ----------------- ------------------------ ------------------- --------------------
  Hero image        Full width               Flexible            Flexible
  Image collage     Stack or compact split   Split               Asymmetric grid
  Product cards     Vertical or swipe        Two columns         Multi-column
  Business cards    Vertical                 Two columns         Multi-column
  Data table        Scroll container         Scroll or full      Full
  Map               Full width               Flexible            Wide map + details
  Source previews   Compact                  Compact/expanded    Expanded
  Chart             Responsive width         Responsive width    Wider plot
  Video             Responsive player        Responsive player   Responsive player

Never shrink text below accessible sizes just to fit more columns.
Prefer scrolling or stacking.

------------------------------------------------------------------------

# 15. Component implementation specifications

The following are the initial build requirements for the major
renderers.

## 15.1 Text renderer

Requirements: - Markdown parsing. - Headings, paragraphs, lists and
blockquotes. - Safe links. - Code blocks with copy controls. - Math
rendering when supported. - Streaming-safe incomplete blocks. -
Accessible semantic markup.

## 15.2 Hero image renderer

Required data: - Valid image URL or approved image asset reference. -
Alt text. - Optional caption and source.

Requirements: - Responsive image sizing. - Aspect-ratio support. - Lazy
loading below the fold. - Loading and failure states. - Image
attribution. - Lightbox only when supported.

## 15.3 Image gallery and collage

Requirements: - Grid, carousel and asymmetric collage modes. - Stable
image IDs. - Duplicate-image detection. - Image count limits. -
Responsive layout. - Keyboard navigation. - Accessible image
descriptions. - Per-image provenance. - Lazy loading.

## 15.4 Business renderer

Required fields depend on the provider, but must be grounded: - Business
name. - Address or location. - Category. - Optional rating, hours, price
and phone.

Requirements: - Never invent missing business data. - Distinguish
unknown from closed. - Show only supported fields. - Map links must use
real locations. - Business images must be associated with the correct
business. - Keep ratings tied to their provider/source.

## 15.5 Product renderer

Requirements: - Product identity. - Current displayed price only when
supplied. - Merchant and purchase URL only when available. -
Specifications and review data with provenance. - Clear unavailable
states. - Comparison fields must be normalized before comparison.

## 15.6 Map renderer

Requirements: - Use a real map provider or supported map component. -
Ground every pin in a returned business reference, address or
coordinates. - Include destination country when known. - Distinguish
route data from location-only pins. - Do not fabricate travel times. -
Support empty/error states. - Provide text alternatives for key
directions.

## 15.7 Chart renderer

Requirements: - Validate chart type and series. - Validate numerical
data. - Label axes and units. - Provide accessible summary/table
alternatives. - Avoid misleading scales. - Handle empty and invalid
datasets. - Do not create chart data from unsupported assumptions.

## 15.8 Table renderer

Requirements: - Semantic table structure. - Column labels. - Responsive
overflow handling. - Stable row keys. - Optional sorting only when
implemented. - Accessible headers. - Empty and loading states.

## 15.9 News and article renderer

Requirements: - Article title. - Publisher. - Publication date only when
known. - Summary. - Valid original URL. - Article image with correct
attribution. - No invented headlines or publication metadata.

## 15.10 Video and audio renderers

Requirements: - Supported media URL/provider. - Playback controls. -
Loading and error states. - Captions/transcripts where available. - No
autoplay with sound. - Respect reduced-motion and data-saving
preferences.

## 15.11 Document renderer

Requirements: - File name. - File type. - File size if available. -
Preview only when supported. - Download action only when the file
reference is valid. - Clear unavailable and permission-denied states. -
Do not infer sandbox paths from filenames.

## 15.12 Interactive renderer

Requirements: - Explicit schema for each control. - Controlled state. -
Validation. - Keyboard access. - Clear action labels. - Error and
success states. - Confirmation for consequential actions. - No inert
controls pretending to work.

------------------------------------------------------------------------

# 16. Fallback and error-handling engine

## 16.1 Fallback hierarchy

``` text
Preferred component
       |
       v
Can validate and render?
   /          \
 Yes           No
 |              |
Render      Registered fallback?
               /       \
             Yes        No
              |          |
        Render fallback  Render safe text
```

## 16.2 Error categories

``` ts
export type VERAErrorCode =
  | "INVALID_PAYLOAD"
  | "MISSING_REQUIRED_FIELD"
  | "SOURCE_UNAVAILABLE"
  | "INVALID_URL"
  | "UNSUPPORTED_COMPONENT"
  | "PROVIDER_UNAVAILABLE"
  | "RENDER_FAILURE"
  | "LAYOUT_OVERFLOW"
  | "PERMISSION_DENIED"
  | "STREAM_INTERRUPTED";
```

User-facing messages must be concise and understandable. Keep stack
traces and internal provider errors in protected diagnostics, not in the
chat transcript.

## 16.3 Fallback examples

  -----------------------------------------------------------------------
  Failure                             Fallback
  ----------------------------------- -----------------------------------
  Image unavailable                   Alt text or image placeholder

  Gallery has one valid image         Single image

  Map unavailable                     Location text and valid external
                                      directions link if available

  Chart invalid                       Explain data issue and show
                                      validated table/text

  Source unavailable                  Mark source unavailable; do not
                                      fabricate

  Product details missing             Show only verified fields

  Video unsupported                   Show media link or transcript if
                                      available

  Component unsupported               Safe text rendering
  -----------------------------------------------------------------------

------------------------------------------------------------------------

# 17. Quality scoring and observability

## 17.1 Quality dimensions

-   Content fidelity.
-   Evidence integrity.
-   Layout correctness.
-   Responsive behaviour.
-   Accessibility.
-   Performance.
-   Interaction correctness.
-   Fallback correctness.
-   Duplication control.

## 17.2 Proposed score

``` ts
export function calculateQualityScore(m: {
  content: number;
  evidence: number;
  layout: number;
  responsive: number;
  accessibility: number;
  performance: number;
  interaction: number;
}) {
  return (
    0.20 * m.content +
    0.20 * m.evidence +
    0.15 * m.layout +
    0.15 * m.responsive +
    0.10 * m.accessibility +
    0.10 * m.performance +
    0.10 * m.interaction
  );
}
```

Each input must be normalized to 0--1. A high average must not override
a critical failure such as a fabricated citation, unsafe action or
broken navigation.

## 17.3 Telemetry

Recommended non-sensitive metrics:

-   Time to first text.
-   Time to first visual.
-   Time to completed response.
-   Component render failures.
-   Image load failures.
-   Layout overflow count.
-   Citation validation failures.
-   Duplicate component count.
-   Fallback frequency.
-   Interaction success/failure.
-   Memory/performance indicators where available.

Do not log private message content, credentials, tokens or sensitive
user information in analytics by default. Use privacy-preserving event
metadata and follow the application's data policy.

------------------------------------------------------------------------

# 18. Testing strategy

## 18.1 Unit tests

Test: - Response normalization. - Segmentation. - Intent
classification. - Opportunity scoring. - Component registration. -
Required-field validation. - Citation reference integrity. - URL
validation. - Deduplication. - Layout scoring. - Fallback selection. -
Stream reconciliation.

## 18.2 Integration tests

Test complete paths: - Provider output → normalized response → text
renderer. - Search output → citations → source list. - Image results →
gallery → attribution. - Business results → business cards → map. -
Structured data → chart/table. - Stream events → stable incremental
UI. - Invalid payload → safe fallback.

## 18.3 Visual regression tests

Capture screenshots for: - Mobile light theme. - Mobile dark theme. -
Tablet. - Desktop. - Hero image. - Asymmetric collage. - Carousel. -
Product comparison. - Business/map combination. - Chart and table. -
Citation previews. - Long response. - Loading and error states.

Compare screenshots at controlled viewport sizes. Avoid brittle tests
based on tiny anti-aliasing differences.

## 18.4 Accessibility tests

Verify: - Keyboard navigation. - Focus visibility. - Semantic
headings. - Alt text. - Screen-reader labels. - Color contrast. - Touch
target dimensions. - Reduced-motion behaviour. - Accessible chart
summaries. - Table headers and relationships.

## 18.5 Performance tests

Measure: - Initial JS cost. - Component bundle cost. - Render time. -
Re-render count. - Image transfer size. - Memory usage. - Scroll
smoothness. - Streaming update frequency.

Use lazy loading and code splitting for expensive component families.

------------------------------------------------------------------------

# 19. Acceptance criteria

VERA is not ready for production until all critical requirements pass.

## Core functionality

-   [ ] Every provider adapter emits the canonical schema.
-   [ ] Plain text remains plain text when no visual adds value.
-   [ ] Visual candidates are ranked using explicit features.
-   [ ] Required data is validated before rendering.
-   [ ] Component registry supports safe extension.
-   [ ] Conflicting and duplicate components are resolved.
-   [ ] Layout responds to viewport size.

## Citations

-   [ ] Citations point to actual source records.
-   [ ] Claim/source relationships are preserved.
-   [ ] Source URLs are validated.
-   [ ] Missing sources are not invented.
-   [ ] Citation placement is consistent.
-   [ ] Source previews have useful fallbacks.

## Rendering

-   [ ] Images, galleries and collages work.
-   [ ] Business and product components work.
-   [ ] Maps use grounded locations.
-   [ ] Charts validate data.
-   [ ] Tables are responsive.
-   [ ] Documents and media have proper states.
-   [ ] Interactions work and are accessible.

## Streaming

-   [ ] Text streams progressively.
-   [ ] Stable IDs prevent duplicate blocks.
-   [ ] Pending components update correctly.
-   [ ] Interrupted streams recover gracefully.
-   [ ] Errors are user-friendly.

## Security and quality

-   [ ] Untrusted HTML/JS cannot execute.
-   [ ] Actions use an allowlist.
-   [ ] External URLs are validated.
-   [ ] Sensitive data is excluded from telemetry.
-   [ ] Accessibility tests pass.
-   [ ] No critical layout overflow.
-   [ ] No fabricated citations or source data.
-   [ ] Production build and regression suite pass.

------------------------------------------------------------------------

# 20. Implementation roadmap

Do not attempt to ship every component family in one untested change.
Build the shared foundation first, then expand by capability.

  -----------------------------------------------------------------------
  Phase                   Deliverable             Exit gate
  ----------------------- ----------------------- -----------------------
  0                       Repository audit and    Existing systems
                          architecture mapping    documented

  1                       Canonical response      Schema tests pass
                          contracts               

  2                       Provider adapters       Fixtures normalize
                                                  correctly

  3                       Segmentation and intent Classification tests
                                                  pass

  4                       Registry and            Selection tests pass
                          opportunity engine      

  5                       Text, image and gallery Visual tests pass
                          renderers               

  6                       Citation/evidence       Source integrity tests
                          engine                  pass

  7                       Business, product and   Grounding tests pass
                          map renderers           

  8                       Charts and tables       Data and responsive
                                                  tests pass

  9                       Documents and media     Fallback tests pass

  10                      Interaction engine      Action and
                                                  accessibility tests
                                                  pass

  11                      Streaming and           Stream integration
                          reconciliation          tests pass

  12                      Responsive and styling  Device matrix passes
                          optimization            

  13                      QA, telemetry and       Acceptance gates pass
                          performance             

  14                      Controlled rollout      No critical regressions
  -----------------------------------------------------------------------

## 20.1 Rollout strategy

Use feature flags:

``` ts
export const VERA_FEATURES = {
  enabled: true,
  imageGallery: true,
  imageCollage: true,
  citations: true,
  businessCards: false,
  maps: false,
  productCards: false,
  charts: false,
  interactiveWidgets: false,
  progressiveRendering: false
};
```

The values above are example rollout defaults, not statements about
AURORA's current feature state. Enable capabilities only after their
implementations and dependencies are verified.

Roll out by component family, monitor errors, and keep a rollback path.

------------------------------------------------------------------------

# 21. Master orchestration reference

The following is a simplified orchestration contract. Production code
should use dependency injection, typed results, cancellation signals,
structured errors and incremental event delivery.

``` ts
export async function renderVERA(
  input: unknown,
  context: RenderContext,
  dependencies: VERADependencies
) {
  const response = await dependencies.adapter.normalize(input);

  const parsed = dependencies.parser.parse(response);

  const intent = dependencies.intent.classify(
    parsed,
    context.userRequest
  );

  const semantic = dependencies.semantic.analyze(parsed);

  const evidence = dependencies.evidence.process(
    parsed,
    response.sources
  );

  const opportunities = dependencies.opportunities.detect({
    parsed,
    intent,
    semantic,
    evidence
  });

  const ranked = dependencies.components.rank(opportunities);

  const selected = dependencies.conflicts.resolve(ranked);

  const layout = dependencies.layout.optimize(
    selected,
    context.viewport
  );

  const style = dependencies.styles.resolve(
    selected,
    context.theme
  );

  const actions = dependencies.interactions.build(
    selected,
    context.permissions
  );

  const validated = dependencies.validator.validate({
    response,
    selected,
    layout,
    style,
    actions,
    evidence
  });

  return dependencies.renderer.renderIncrementally(
    validated,
    context.signal
  );
}
```

## 21.1 Render context

``` ts
export interface RenderContext {
  userRequest: string;
  viewport: {
    width: number;
    height: number;
    device: "mobile" | "tablet" | "desktop";
  };
  theme: "light" | "dark" | "system";
  locale: string;
  permissions: string[];
  reducedMotion: boolean;
  signal?: AbortSignal;
}
```

## 21.2 Dependency interface

``` ts
export interface VERADependencies {
  adapter: {
    normalize(input: unknown): Promise<VERAResponse>;
  };
  parser: {
    parse(response: VERAResponse): ParsedBlock[];
  };
  intent: {
    classify(
      parsed: ParsedBlock[],
      userRequest: string
    ): UserIntent;
  };
  semantic: {
    analyze(parsed: ParsedBlock[]): unknown;
  };
  evidence: {
    process(
      parsed: ParsedBlock[],
      sources: SourceRecord[]
    ): unknown;
  };
  opportunities: {
    detect(input: unknown): unknown[];
  };
  components: {
    rank(candidates: unknown[]): unknown[];
  };
  conflicts: {
    resolve(candidates: unknown[]): unknown[];
  };
  layout: {
    optimize(
      selected: unknown[],
      viewport: RenderContext["viewport"]
    ): unknown;
  };
  styles: {
    resolve(
      selected: unknown[],
      theme: RenderContext["theme"]
    ): unknown;
  };
  interactions: {
    build(
      selected: unknown[],
      permissions: string[]
    ): VERAAction[];
  };
  validator: {
    validate(input: unknown): unknown;
  };
  renderer: {
    renderIncrementally(
      validated: unknown,
      signal?: AbortSignal
    ): AsyncIterable<unknown>;
  };
}
```

------------------------------------------------------------------------

# 22. Developer build instructions

## Step 1 --- Audit the current AURORA implementation

Inspect the existing chat rendering path and identify the message
schema, streaming path, markdown renderer, source model, image component
and design tokens.

Do not rewrite unrelated application features.

## Step 2 --- Introduce contracts

Create the `vera/contracts` types and runtime schemas. Add fixtures for
plain text, citations, images, tables, products, business results and
tool responses.

## Step 3 --- Build adapters

Normalize existing provider outputs into the canonical response format.
Preserve source IDs and tool provenance.

## Step 4 --- Build the registry

Register only renderers that already exist and pass validation. Add
capability flags.

## Step 5 --- Implement opportunity scoring

Start with deterministic rules. Tune the thresholds with a
representative fixture suite. Avoid relying on an LLM for decisions that
can be made safely and deterministically.

## Step 6 --- Implement layout and styling

Use the current AURORA design system. Verify mobile first, then tablet
and desktop.

## Step 7 --- Implement citation handling

Make source records and claim associations first-class data. Validate
them before UI rendering.

## Step 8 --- Add component families

Implement images and galleries first, then citations,
business/product/map, data, documents/media and interactions.

## Step 9 --- Add streaming reconciliation

Use stable IDs and patch-based updates. Test interrupted and
out-of-order events.

## Step 10 --- Run quality gates

Run lint, type checks, unit tests, integration tests, visual tests,
accessibility tests and production build.

## Step 11 --- Roll out safely

Enable one component family at a time behind feature flags. Monitor
failures and preserve rollback.

------------------------------------------------------------------------

# 23. Definition of done

VERA is considered implemented when:

1.  The canonical schema is used by the actual chat rendering path.
2.  Existing provider outputs are normalized through adapters.
3.  The visual opportunity engine makes real component decisions.
4.  Component decisions are data-validated.
5.  The registry drives actual renderers.
6.  Layout selection is responsive.
7.  Citations preserve source provenance.
8.  Streaming updates are stable.
9.  Interactions are functional and authorized.
10. Fallbacks are tested.
11. The Android/mobile interface remains performant.
12. The automated acceptance suite passes.
13. A production build is verified.
14. Feature flags and rollback are available.

**A catalogue, mockup or set of static cards alone does not satisfy the
definition of done.**

------------------------------------------------------------------------

# Appendix A --- Example normalized response

``` json
{
  "id": "response-example-001",
  "schemaVersion": "1.0",
  "status": "complete",
  "provider": "example-provider",
  "createdAt": "2026-12-18T12:00:00.000Z",
  "updatedAt": "2026-12-18T12:00:01.000Z",
  "segments": [
    {
      "id": "segment-text-001",
      "order": 0,
      "kind": "text",
      "payload": {
        "markdown": "Here is the comparison."
      },
      "status": "ready"
    },
    {
      "id": "segment-table-001",
      "order": 1,
      "kind": "table",
      "payload": {
        "columns": [
          { "id": "name", "label": "Name" },
          { "id": "status", "label": "Status" }
        ],
        "rows": [
          { "name": "Example A", "status": "Available" },
          { "name": "Example B", "status": "Unknown" }
        ]
      },
      "status": "ready"
    }
  ],
  "sources": [],
  "metadata": {
    "locale": "en"
  }
}
```

This is sample data for testing, not a factual result.

# Appendix B --- Suggested package boundaries

Keep the core algorithm framework-independent:

-   `@aurora/vera-core`: contracts, scoring, selection, conflict
    resolution.
-   `@aurora/vera-adapters`: provider and tool normalization.
-   `@aurora/vera-evidence`: sources, claims and citation validation.
-   `@aurora/vera-react`: React renderers and hooks, if AURORA uses
    React.
-   `@aurora/vera-testkit`: fixtures, validators and test helpers.

These can initially live as folders in one repository. Split them into
packages only when there is a real reuse or release-management need.

# Appendix C --- Engineering rules

1.  Never couple the renderer directly to one AI provider.
2.  Never trust raw model output as executable UI.
3.  Never fabricate source evidence.
4.  Never render an unsupported component.
5.  Never show a fake loading state after a task has already failed.
6.  Never hide a real error behind a success state.
7.  Never make controls appear functional when they are inert.
8.  Never use a map without grounded location data.
9.  Never use a chart without validated data.
10. Never make a citation point to an unrelated source.
11. Never block ordinary text while waiting for optional visuals.
12. Never let visual complexity overwhelm the answer.
13. Keep stable IDs across streaming updates.
14. Keep provider-specific logic inside adapters.
15. Keep rendering and authorization separate.
16. Keep telemetry privacy-preserving.
17. Test every component at mobile width.
18. Maintain fallbacks for every optional capability.
19. Reuse existing AURORA infrastructure when sound.
20. Verify production behaviour rather than relying on code inspection
    alone.

------------------------------------------------------------------------

**End of specification.**

VERA is the proposed complete visual response architecture for AURORA.
Implementation must be validated against the current repository, actual
provider/tool contracts, device constraints and automated tests.
