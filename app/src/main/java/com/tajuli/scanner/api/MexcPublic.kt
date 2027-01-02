package com.tajuli.scanner.api

import com.tajuli.scanner.model.Chain
import com.tajuli.scanner.model.Currency
import com.tajuli.scanner.model.Exchange

// MEXC's public exchangeInfo gives a contract but no reliable chain ID.
// Source: Block Explorer links on https://www.mexc.com/how-to-buy/{SYMBOL}.
// Require the current market to confirm the contract. Never infer transfer availability.
private val explorerContracts = mapOf(
    "1INCH" to Chain("ETH", "0x111111111117dc0aa78b770fa6a738034120c302"),
    "AAVE" to Chain("ETH", "0x7fc66500c84a76ad7e9c93437bfc5ac33e2ddae9"),
    "AERO" to Chain("BASE", "0x940181a94A35A4569E4529A3CDfB74e38FD98631"),
    "ARB" to Chain("ARB", "0x912CE59144191C1204E64559FE8253a0e49E6548"),
    "AXS" to Chain("ETH", "0xbb0e17ef65f82ab018d8edd776e8dd940327b28b"),
    "BABYDOGE" to Chain("SOL", "7dUKUopcNWW6CcU4eRxCHh1uiMh32zDrmGf6ufqhxann"),
    "BAL" to Chain("ETH", "0xba100000625a3754423978a60c9317c58a424e3D"),
    "BANANA" to Chain("ETH", "0x38e68a37e401f7271568cecaac63c6b1e19130b4"),
    "BAT" to Chain("ETH", "0x0d8775f648430679a709e98d2b0cb6250d2887ef"),
    "BOME" to Chain("SOL", "ukHH6c7mMyiWCf1b9pnWe25TSpkDDt3H5pQZgZ74J82"),
    "BONK" to Chain("SOL", "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"),
    "BROCCOLI" to Chain("BSC", "0x6d5ad1592ed9d6d1df9b93c793ab759573ed6714"),
    "CAKE" to Chain("ETH", "0x152649eA73beAb28c5b49B26eb48f7EAD6d4c898"),
    "COMP" to Chain("ETH", "0xc00e94cb662c3520282e6f5717214004a7f26888"),
    "COW" to Chain("ETH", "0xDEf1CA1fb7FBcDC777520aa7f396b4E015F497aB"),
    "CRV" to Chain("ETH", "0xD533a949740bb3306d119CC777fa900bA034cd52"),
    "ENA" to Chain("ETH", "0x57e114B691Db790C35207b2e685D4A43181e6061"),
    "ENS" to Chain("ETH", "0xC18360217D8F7Ab5e7c516566761Ea12Ce7F9D72"),
    "FLOKI" to Chain("ETH", "0xcf0c122c6b73ff809c693db761e7baebe62b6a2e"),
    "GRT" to Chain("ETH", "0xc944e90c64b2c07662a292be6244bdf05cda44a7"),
    "ID" to Chain("ETH", "0x2dfF88A56767223A5529eA5960Da7A3F5f766406"),
    "JUP" to Chain("SOL", "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"),
    "LDO" to Chain("ETH", "0x5a98fcbea516cf06857215779fd812ca3bef1b32"),
    "LINK" to Chain("ETH", "0x514910771af9ca656af840dff83e8264ecf986ca"),
    "LISTA" to Chain("BSC", "0xFceB31A79F71AC9CBDCF853519c1b12D379EdC46"),
    "LQTY" to Chain("ETH", "0x6DEA81C8171D0bA574754EF6F8b412F2Ed88c54D"),
    "MANA" to Chain("ETH", "0x0f5d2fb29fb7d3cfee444a200298f468908cc942"),
    "MASK" to Chain("ETH", "0x69af81e73a73b40adf4f3d4223cd9b1ece623074"),
    "MX" to Chain("ETH", "0x11eef04c884e24d9b7b4760e7476d06ddf797f36"),
    "ONDO" to Chain("ETH", "0xfAbA6f8e4a5E8Ab82F62fe7C39859FA577269BE3"),
    "OP" to Chain("OP", "0x4200000000000000000000000000000000000042"),
    "PENDLE" to Chain("ETH", "0x808507121b80c02388fad14726482e061b8da827"),
    "PEOPLE" to Chain("ETH", "0x7a58c0be72be218b41c608b7fe7c5bb630736c71"),
    "PEPE" to Chain("ETH", "0x6982508145454ce325ddbe47a25d4ec3d2311933"),
    "POL" to Chain("ETH", "0x455e53CBB86018Ac2B8092FdCd39d8444aFFC3F6"),
    "PYTH" to Chain("SOL", "HZ1JovNiVvGrGNiiYvEozEVgZ58xaU3RKwX8eACQBCt3"),
    "SAND" to Chain("ETH", "0x3845badAde8e6dFF049820680d1F14bD3903a5d0"),
    "SHIB" to Chain("ETH", "0x95ad61b0a150d79219dcf64e1e6cc01f0b64c4ce"),
    "SNX" to Chain("ETH", "0xc011a73ee8576fb46f5e1c5751ca3b9fe0af2a6f"),
    "SUSHI" to Chain("ETH", "0x6b3595068778dd592e39a122f4f5a5cf09c90fe2"),
    "THE" to Chain("BSC", "0xf4c8e32eadec4bfe97e0f595add0f4450a863a11"),
    "TRUMP" to Chain("SOL", "6p6xgHyF7AeE6TZkSmFsko444wqoP15icUSqi2jfGiPN"),
    "TWT" to Chain("BSC", "0x4b0f1812e5df2a09796481ff14017e6005508003"),
    "UNI" to Chain("ETH", "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984"),
    "USDC" to Chain("ETH", "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48"),
    "VIRTUAL" to Chain("ETH", "0x44ff8620b8cA30902395A7bD3F2407e1A091BF73"),
    "WIF" to Chain("SOL", "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm"),
    "WLD" to Chain("ETH", "0x163f8c2467924be0ae7b5347228cabf260318753"),
    "XVS" to Chain("ETH", "0xd3CC9d8f3689B83c91b7B59cAB4946B063EB894A"),
    "YFI" to Chain("ETH", "0x0bc529c00c6401aef6d220be8c6ea1667f6ad93e"),
    "ZRO" to Chain("ETH", "0x6985884C4392D348587B19cb9eAAf157F13271cd")
)

// Additional native USDC network listings published by MEXC, see README.
private val usdcRoutes = listOf(
    Chain("MATIC", "0x3c499c542cef5e3811e1192ce70d8cc03d5c3359"),
    Chain("ARB", "0xaf88d065e77c8cc2239327c5edb3a432268e5831"),
    Chain("OP", "0x0b2c639c533813f4aa9d7837caf62653d097ff85")
)

internal fun publicAsset(market: MxMarket): Currency? {
    val symbol = market.baseAsset ?: return null
    val primary = explorerContracts[symbol] ?: return null
    val routes = if (symbol == "USDC") usdcRoutes + primary else listOf(primary)
    val matched = routes.singleOrNull {
        val network = Exchange.MEXC.network(it.name) ?: return@singleOrNull false
        val address = network.normalize(it.contractAddress) ?: return@singleOrNull false
        address == network.normalize(market.contractAddress)
    } ?: return null
    return Currency(symbol, name = market.fullName, chains = listOf(matched))
}
