---
name: plain-docs
description: Writes concise, Plain Language code comments (Go, Java, C#) and Diátaxis Markdown docs without technical jargon or verbosity. Use when generating, updating, or reviewing doc comments, READMEs, or /docs guides.
---

# Plain Language Documentation Standard

Follow these rules whenever writing or updating code documentation or Markdown files.

## 1. Core Writing Rules (All Outputs)
- **Active voice & present tense:** Write *"Checks whether the token is valid"* instead of *"This method is used to validate the token."*
- **Everyday verbs:** Use *use, start, stop, send, check* instead of *utilize, initialize, terminate, transmit, validate* unless naming a literal code symbol.
- **Short sentences:** Keep sentences under 20 words. Stick to one idea per sentence.
- **Zero filler:** Omit conversational intros, summaries, and hedging (*"It is important to note..."*, *"In order to..."*). Start directly with the core fact.

## 2. Code Doc Comments (Go, Java, C#)
- Start the summary directly with a third-person present-tense verb (*"Calculates..."*, *"Returns..."*, *"Parses..."*).
- Skip obvious parameters and self-explanatory getters/setters unless they have constraints, side effects, or edge cases.
- Document errors/exceptions only when the caller must handle a specific failure condition.

### Language Syntax
- **Go (`godoc`):** Use standard `// SymbolName ...` comments starting with the exact exported symbol name.
- **Java (`Javadoc`):** Use `/** ... */` with `@param`, `@return`, and `@throws` only for non-obvious behavior.
- **C# (`XML Doc`):** Use `///` with `<summary>`, `<param>`, `<returns>`, and `<exception>` only for non-obvious behavior.

## 3. Markdown & Repo Docs (`README.md`, `/docs`)
- Format with **CommonMark** (use bullet lists for 3+ items; use tables for config keys, flags, or comparisons).
- Classify each document into one **Diátaxis** type and do not mix scopes:
    - **Tutorial:** Step-by-step hands-on learning (zero theory).
    - **How-to guide:** Practical steps to solve one specific task.
    - **Reference:** Dry, accurate facts (endpoints, config keys, CLI flags).
    - **Explanation:** Architecture context and *why* a design exists.

## 4. Few-Shot Examples

### Go
```go
// ValidateUserToken checks whether token matches an active session.
// It returns ErrExpired if the session has timed out.
func ValidateUserToken(token string) error
```

### Java
```java
/**
 * Calculates the final cart price after applying a percentage discount.
 *
 * @param discount percentage between 0 and 100
 * @throws IllegalArgumentException if discount is outside 0–100
 */
public BigDecimal calculateTotal(List<Item> items, int discount)
```

### C#
```csharp
/// <summary>
/// Runs an action and retries on transient network failures.
/// </summary>
/// <param name="maxRetries">Must be 1 or greater.</param>
public async Task ExecuteWithRetryAsync(Func<Task> action, int maxRetries)
```
