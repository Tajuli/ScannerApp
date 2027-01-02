# ScannerApp

A read-only Kotlin and Material 3 scanner for Android 7.0 or later. No required login, order entry or analytics. Public mode needs no API keys. Prices are observations from public APIs, with no execution guarantee.

## Start scanning

Tap **Refresh** on Scan, Watchlist or Details to request market data. Opening or resuming the app shows the last local snapshot. Changing settings, navigating, pulling down and returning from other apps never start a scan.

In **Settings → Spot exchanges**, select one or more of Gate.io (default), Bitget, HTX, MEXC and KuCoin. Set optional minimum and maximum 24h volumes separately for CEX markets (USDT) and the selected DEX pool (USD). Tap **Save settings**, then **Refresh** on Scan or Watchlist. Each blank field leaves that side unrestricted. Both ends are inclusive. A maximum of 0 selects only reported zeros. When a DEX limit is active, unknown DEX volume does not qualify. Saved limits apply to Scan and alerts. Wider limits and more exchanges can increase scan time.

- Each exchange has its own price, gap, alerts and favorite. The scanner shares DEX lookups for the same chain and contract across exchanges. If an exchange fails, results from other exchanges remain available with a warning.
- Cards show the applicable CEX ask or bid (USDT) and DEX price (USD). Last trade is separately labeled in Details. Tap **Copy contract** on Scan, Watchlist or Details to copy the entire token address, including case on Solana. The list abbreviates the address. Details shows it in full.
- **Filters** can narrow the current results independently by CEX and DEX 24h volume. Both ends are optional and inclusive. Unknown DEX volume is excluded only when a DEX volume bound is active.
- Search symbols, names, pairs (ABC/USDT or ABC_USDT), chains, exchange names, DEX names, token and pool addresses. Use **Filters** for signed gap bounds, minimum liquidity, CEX and DEX volume, minimum score, chain, risk and DEX. The filters and ordering apply to both lists.
- The default order is **Highest gap**, from the largest positive gap down through zero to the most negative gap. **Highest gap** and **Lowest gap** use the signed value. **Newest listing** orders by Gate's reported buy start within the matched set.
- Star a market for the local **Watchlist**. Markets on enabled exchanges continue to update outside the volume limits. Disabled exchanges retain their last saved quotes. A missing or failed refresh leaves the saved quote with its original timestamp. CSV exports the displayed rows through the Android document picker.
- Tap a card for the contract, pool, external links, quote time, bid/ask, assumptions, risks and charts. **Activity** includes the five highest gaps and recent scans including watchlist matches. Room keeps up to 60 scans and separate favorite snapshots. Charts only compare the same pool and require at least two real samples.
- Only a manual refresh evaluates alerts. No periodic worker or timer runs. If a request fails, tap **Refresh** again to retry.
- Alerts can be limited to the watchlist. A new threshold crossing (including a first qualifying observation) can notify once, with a 15-minute cooldown per exchange and token. Liquidity changes use absolute percentage. Volume spikes compare rolling DEX 24h volume with its previous observation. Zero baselines and changes of pool do not trigger those two rules. Android 13+ requires notification permission.

## Amount-specific swap quotes

- **Settings → Swap quotes** starts at 100 USD and up to three routes per manual scan. Set 0–10. The scanner first screens same-chain open routes using pool gaps and the current filters. It quotes the first matches in the selected order, using highest pool gap as the starting order for Net profit and Swap gap. Watchlist refresh prioritizes saved rows. The Refresh button in Details rescans and quotes the selected contract only. No orders, approvals, transaction submission or wallet access.
- On EVM networks KyberSwap routes provide exact-input output amounts. On Solana Jupiter order is queried without a taker. LI.FI supplies decimals only when network ID and contract match. Settlement uses native USDC or Binance-Peg USDT on BNB Smart Chain, assumed at USD parity. Swapping an asset to itself is skipped. A quote can route through other pools on that same chain. Providers receive chain, token and/or amount. No CEX credentials are passed to the swap services.
- For CEX purchases, walk asks with the budget, apply withdrawal limits and fees, then quote the estimated wallet receipt. For DEX purchases, quote the stablecoin budget then sell the entire output across CEX bids. If the returned book cannot fill the amount, the swap estimate is unavailable. Per-service pacing, two concurrent routes and a 12-second timeout per route bound the additional traffic.
- For CEX purchases the displayed swap gap is the return after token withdrawal and rounding. Details shows the original average price gap as well. Reverse routes retain the signed gap of 100 × (average DEX price / average CEX price − 1). Gross return is 100 × (proceeds / budget − 1) in the screened direction. A negative gap can correspond to a positive reverse return. The DEX output already reflects route fees and price impact. The original pool score and pool gap remain available. Unchecked or failed routes retain a labeled pool comparison only. Historical quotes are snapshots.
- Estimated net USD subtracts budget, CEX taker cost on the CEX notional, a slippage buffer on proceeds, other USD costs and swap gas. Supply taker rate, buffer and other costs in Settings. The old combined withdrawal and other costs setting is ignored to avoid double counting. A manual gas value replaces the provider estimate and is required for Solana. Blank required costs leave net UNKNOWN. Review assumptions per exchange and network. Include approval, extra L1 or wallet transfer costs under other costs as applicable. Do not include the token withdrawal fee again.
- **Net profit** and **Swap gap** sort quoted results first. Alerts identify pool or swap comparisons. Failed quotes and quoted losses suppress gap and score alerts. Volume and liquidity alerts use pool observations.

## Withdrawal fees in tokens

- A manual Refresh reads fees on the exact exchange, asset and network from Bitget, HTX and KuCoin currency metadata, and optionally from authenticated MEXC and Gate.io data. Bitget uses fixed plus extra proportional fees, HTX supports fixed or bounded ratio and KuCoin uses the larger of the rate charge and minimum. MEXC uses its reported network fee. Gate uses the selected network's fixed charge and percentage, with a currency rate only if no network rates were supplied. Missing or ambiguous schedules stay unknown.
- For Gate.io enable optional Wallet read-only access under Settings. For MEXC use SPOT_ACCOUNT_READ. Use dedicated keys without trading or withdrawal permission on a trusted build. Credentials are kept in separate memory-only sessions cleared on disconnect or app stop. Gate signs GET /api/v4/wallet/withdraw_status only. A failed Gate fee lookup leaves public prices available. MEXC public mode has no verified transfer route.
- For CEX → DEX, round the order book purchase down to available withdrawal precision and step, check reported minimum and maximum, then subtract the fee in base tokens rounded up to token precision. Reject a nonpositive receipt. For a purchase of 1,000 tokens with a 10-token fee the exact-input request uses 990 tokens. DEX → CEX does not charge a CEX withdrawal.
- When a fee is unknown, open Details, enter the total fee in tokens and tap Refresh. This applies only to this exchange, contract and chain for this request. Fresh API data has priority. Blank leaves the quote unknown. Cards, Details and CSV show the applied fee and wallet amount. Saved observations record the estimate, never a reusable override.
- Fees and limits may change in transit. Unreported taxes, account quotas, individual discounts, trading lot sizes, unsupported withdrawal increments, delays and stablecoin depegs are not simulated. Trading fees are modeled as a separate USD cost. Confirm the final receipt with the exchange.

## Same-chain comparisons and transfers

A CEX spot pair has a single quoted price. Each supported transfer network gets its own comparison with a DEX base token on that exact chain and contract. For example, Polygon and BNB Smart Chain produce separate cards, even if their hexadecimal addresses are identical. Neither a symbol nor a larger pool on another chain can override the match. Different prices on the same network can still occur. The highest-liquidity price is indicative and may be an outlier.

- Cards, details, share and CSV include separate deposit and withdrawal status at scan time. BLOCKED includes delayed withdrawals. UNKNOWN means there is insufficient evidence. A saved quote can be stale.
- **Filters → Open transfer route only** defaults on in Scan. It requires withdrawal for a positive gap (CEX to DEX) or deposit for a negative gap (DEX to CEX). Blocked, delayed or unknown routes and missing, crossed or non-crossing order book quotes cannot trigger alerts, enter the top five or receive an opportunity gap. Turn this filter off to inspect PRICE ONLY rows. Watchlist includes saved prices by default. Previous snapshots without a confirmed quote side require a manual Refresh. Check account restrictions, minimums and transfer fees at the exchange before acting.
- KuCoin uses /api/v3/currencies, /api/v2/symbols and /api/v1/market/allTickers.
- MEXC uses /api/v3/exchangeInfo and /api/v3/ticker/24hr. Its public contract field does not establish the chain by itself. The public subset requires an exact match to an explorer mapping from the MEXC how-to-buy page for that symbol. Additional native USDC mappings come from the [Polygon](https://www.mexc.com/announcements/article/mexc-will-support-deposits-and-withdrawals-of-native-usdc-on-the-polygon-network-17827791511294), Arbitrum and Optimism network notices. Missing or changed public addresses are excluded. This subset does not verify transfer availability.
- Optional MEXC access calls only the read-only /api/v3/capital/config/getall wallet metadata endpoint in addition to public prices and markets. It uses networkList entries for wider contract coverage and route flags. Only use a dedicated SPOT_ACCOUNT_READ key with no trade or withdrawal permissions in a trusted build. Never send secrets to chat or commit them. The secret signs the request locally. Credentials are held in memory and cleared on app stop or manual disconnect. API failures do not imply an open route. No automatic refresh occurs.

## Market data and interpretation

The [Gate spot API](https://www.gate.com/docs/developers/apiv4/en/) provides /spot/currencies, /spot/currency_pairs and /spot/tickers. Bitget uses /api/v2/spot/public/coins, /api/v2/spot/public/symbols and /api/v2/spot/market/tickers. HTX uses /v2/reference/currencies, /v1/common/symbols and /market/tickers. Pair lists are cached for five minutes per exchange except MEXC. Network and transfer flags are requested again on each manual refresh. Each exchange must provide its own chain and token address. Trading pairs must be tradable, USDT quoted, and have a valid positive last price and nonnegative quote volume. Missing volume is never converted to zero.

[DexScreener](https://docs.dexscreener.com/api/reference) is queried via /tokens/v1/{chain}/{addresses}, with up to 30 per request, at most three requests in a wave and a 260 ms minimum interval between request starts. Transient errors retry twice with backoff. HTTP 429 pauses the affected origin. The scanner uses Ethereum, BNB Smart Chain, Base, Solana, Arbitrum, Polygon, Optimism and Avalanche mappings. Tokens without a known chain and usable address are excluded. EVM addresses compare case-insensitively and Solana is case-sensitive. Multiple symbols on the same exchange sharing one identity are excluded. Only matching DEX base tokens count. Results use the highest reported USD liquidity among returned pools, breaking ties by 24h volume. The upstream batch response may omit pools.

Signed gap = 100 × (DEX USD / CEX reference USDT − 1), assuming 1 USDT ≈ 1 USD. Use ask when DEX is above ask, and bid when DEX is below bid. No route gap is shown inside the spread. This is a signed price comparison before costs, not a realized return. Order depth, pool impact, stale trades, taxes, denomination changes, deposit delays and actual fills remain uncertain.

Opportunity points before rounding and clamping to 0–100 are

- Up to 40 from the absolute gap in percentage points
- 15 / (1 + CEX volume / 1000)
- Up to 25 from liquidity / 4000
- Up to 20 from DEX volume / 5000
- Subtract 0.4 × risk

Risk is a heuristic capped at 100. Low (<10,000 USD) or unknown liquidity adds 35, absent or zero DEX volume 15, turnover above 20× liquidity 30, zero CEX volume 30, absolute gap ≥80% 35, blocked or delayed transfer 60 (unknown 15), Gate special treatment 30 and different DEX base symbol 60. Lower is below 30, elevated starts at 30 and high starts at 60. HIGH GAP starts at 20% absolute gap. HOT requires positive estimated net, 70 points, positive CEX volume, an open route and risk below 60. WATCH covers the other results.

Chain and contract matching cannot verify a token's safety. Honeypot behavior, taxes, LP locks, holder concentration and contract audit status remain UNKNOWN. No external security service receives your watchlist. The public market providers see requests including token addresses.

## Build and verify

Use JDK 21 (Java 17 bytecode), the included Gradle wrapper, Android SDK Platform 37.0 and Build Tools 36.0.0. Point ANDROID_HOME or an untracked local.properties at the SDK. On Windows PowerShell run

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

On Linux or macOS use ./gradlew with the same arguments. Find app-debug.apk in app/build/outputs/apk/debug/ or the ScannerApp-debug artifact of a successful PR run. Debug signing is for testing only. Release signing is intentionally unconfigured. Keep all keystores and passwords outside source control.
