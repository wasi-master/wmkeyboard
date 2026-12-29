package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.phone.PhoneMetadata
import com.wasimaster.wmkeyboard.core.phone.PhoneNumbers
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSuggestTest {

    private val rates = CurrencyClient.Rates(
        base = "USD",
        rates = mapOf("USD" to 1.0, "BDT" to 120.0, "EUR" to 0.9, "GBP" to 0.8, "INR" to 83.0),
    )

    private val ctx = SmartSuggest.Context(
        precision = 4,
        rates = rates,
        currencyFrom = "USD",
        currencyTo = "BDT",
        currencyDecimals = 2,
        enabledTools = ToolbarTool.entries,
    )

    private fun hit(text: String, context: SmartSuggest.Context = ctx) =
        SmartSuggest.detect(text, context)

    // ---- currency ----

    @Test
    fun currencyReadsEveryWayAnAmountIsWritten() {
        for (typed in listOf("150 usd", "150usd", "150 USD", "150$", "$150", "150 dollar", "150 dollars")) {
            val h = hit(typed)
            assertNotNull("no hit for \"$typed\"", h)
            assertEquals(typed, SmartSuggest.Kind.CURRENCY, h!!.kind)
            assertEquals(typed, "18,000.00 Taka", h.result)
            assertEquals(typed, typed.length, h.replaceSpan)
        }
    }

    @Test
    fun currencyKeepsWhatCameBefore() {
        val h = hit("that will be 150 usd")
        assertEquals("18,000.00 Taka", h?.result)
        // Only "150 usd" is replaced, not the sentence around it.
        assertEquals("150 usd".length, h?.replaceSpan)
    }

    @Test
    fun theCurrencyToAnswerInCanBeNamed() {
        for (typed in listOf("10 usd to eur", "10 USD in EUR", "$10 to euros", "10 dollars in €", "10usd as eur")) {
            val h = hit("that is $typed")
            assertEquals(typed, "9.00 Euro", h?.result)
            assertEquals(typed, typed.length, h?.replaceSpan)
            assertEquals(typed, ToolPrefill.Currency("USD", "EUR", "10"), h?.prefill)
        }
        // "Pound" and "Dollar" are several currencies, so the code says which.
        assertEquals("8.00 GBP", hit("10 usd to gbp")?.result)
        val cad = ctx.copy(rates = rates.copy(rates = rates.rates + ("CAD" to 1.4)))
        assertEquals("1.40 CAD", hit("1 USD to CAD", cad)?.result)
        assertEquals("1.40 CAD", hit("1 usd", cad.copy(currencyTo = "CAD"))?.result)
        // Into itself, or into a word that is no currency, there is nothing to say.
        assertNull(hit("10 usd to usd"))
        assertNull(hit("10 usd to spend"))
    }

    @Test
    fun currencySymbolsMapToTheirCodes() {
        assertEquals("SmartSuggest should read € as EUR", "150 EUR", hit("150€")?.query)
        assertEquals("150 GBP", hit("£150")?.query)
        assertEquals("150 INR", hit("₹150")?.query)
        assertEquals("150 BDT", hit("150 tk")?.query)
    }

    @Test
    fun amountAlreadyInTargetConvertsBackToTheOtherSide() {
        val h = hit("120 bdt")
        assertEquals(SmartSuggest.Kind.CURRENCY, h?.kind)
        assertEquals("1.00 Dollar", h?.result)
    }

    @Test
    fun currencyWithoutRatesIsPendingRatherThanMissing() {
        val h = hit("150 usd", ctx.copy(rates = null))
        assertEquals(SmartSuggest.Kind.CURRENCY, h?.kind)
        assertTrue("should be waiting on rates", h!!.pending)
        assertFalse("fetching as you type, the chip spins", h.awaitingTap)
        assertNull(h.result)
        assertNull(h.insert)
    }

    @Test
    fun aChipThatFetchesOnlyOnATapAsksForIt() {
        val h = hit("150 usd", ctx.copy(rates = null, ratesOnTap = true))
        assertEquals(SmartSuggest.Kind.CURRENCY, h?.kind)
        assertTrue(h!!.pending)
        assertTrue("the chip has to ask for the tap", h.awaitingTap)
        assertNull("nothing to type until the rates are in", h.insert)
        // A coin missing from a loaded table asks the same way.
        val coin = hit("1 btc", ctx.copy(ratesOnTap = true))
        assertTrue(coin!!.pendingCrypto)
        assertTrue(coin.awaitingTap)
        // Rates already loaded need no tap at all.
        val ready = hit("150 usd", ctx.copy(ratesOnTap = true))
        assertEquals("18,000.00 Taka", ready?.result)
        assertFalse(ready!!.awaitingTap)
    }

    @Test
    fun aWeatherChipThatFetchesOnlyOnATapAsksForIt() {
        val asking = hit("will it rain", ctx.copy(weatherAvailable = true, weatherOnTap = true))
        assertEquals(true, asking?.pendingWeather)
        assertTrue("the chip has to ask for the tap", asking!!.awaitingTap)
        assertNull(asking.result)
        // Fetching as you type, the same chip spins instead.
        assertEquals(false, hit("will it rain", ctx.copy(weatherAvailable = true))?.awaitingTap)
    }

    @Test
    fun lowercaseIsoCodesThatAreAlsoEnglishWordsAreIgnored() {
        // "150 try" is a sentence far more often than Turkish lira; the
        // capitalised form still reads as the currency.
        val onlyCurrency = ctx.copy(
            rates = rates.copy(rates = rates.rates + ("TRY" to 32.0)),
            calcEnabled = false, unitsEnabled = false, keywordsEnabled = false,
        )
        assertNull(hit("150 try", onlyCurrency))
        assertEquals("150 TRY", hit("150 TRY", onlyCurrency)?.query)
    }

    @Test
    fun shortAndSpelledOutMagnitudesScaleTheAmount() {
        for (typed in listOf("1.5k usd", "1.5K USD", "1.5k dollars", "1 thousand 500 dollars")) {
            val h = hit(typed)
            assertNotNull("no hit for \"$typed\"", h)
            assertEquals(typed, "180,000.00 Taka", h!!.result)
            assertEquals(typed, typed.length, h.replaceSpan)
        }
        assertEquals("240,000,000.00 Taka", hit("2m usd")?.result)
        assertEquals("240,000,000.00 Taka", hit("2 million dollars")?.result)
        assertEquals("180,000.00 Taka", hit("$1.5k")?.result)
    }

    @Test
    fun aScaledAmountReachesTheConverterAsAPlainNumber() {
        val prefill = hit("1.5k usd")?.prefill as? ToolPrefill.Currency
        assertEquals("USD", prefill?.from)
        assertEquals("1500", prefill?.amount)
        // The chip itself still shows the amount the way it was typed.
        assertEquals("1.5k USD", hit("1.5k usd")?.query)
    }

    @Test
    fun onlyTheLastNumberOfARunIsSpentWhenItStandsAlone() {
        // "1 thousand 500" is one amount; "in 2020 500" is a year and a price.
        val h = hit("in 2020 500 usd")
        assertEquals("60,000.00 Taka", h?.result)
        assertEquals("500 usd".length, h?.replaceSpan)
    }

    @Test
    fun aMagnitudeLetterNeverEatsIntoTheCurrencyCode() {
        // "b" is billion, but not when "bdt" follows it.
        assertEquals("120 BDT", hit("120 bdt")?.query)
        assertEquals("5 bucks", SmartSuggest.Kind.CURRENCY, hit("5 bucks")?.kind)
    }

    @Test
    fun poundsReadAsWeightNotSterling() {
        assertEquals(SmartSuggest.Kind.UNIT, hit("5 pounds")?.kind)
    }

    // ---- cryptocurrency ----

    private val coinRates = rates.copy(
        rates = rates.rates + mapOf(
            "BTC" to 0.000015, "ETH" to 0.0005, "DOGE" to 14.0, "USDT" to 1.0,
            "AVAX" to 0.05, "LINK" to 0.08, "DOT" to 0.25,
        ),
        crypto = setOf("BTC", "ETH", "DOGE", "USDT", "AVAX", "LINK", "DOT"),
    )

    private val coinCtx = ctx.copy(
        rates = coinRates,
        calcEnabled = false,
        unitsEnabled = false,
        keywordsEnabled = false,
    )

    @Test
    fun coinAmountsConvertIntoTheTargetCurrency() {
        assertEquals("8,000,000.00 Taka", hit("1 btc", coinCtx)?.result)
        assertEquals("4,000,000.00 Taka", hit("0.5 BTC", coinCtx)?.result)
        assertEquals("16,000,000.00 Taka", hit("2 bitcoin", coinCtx)?.result)
        assertEquals("857.14 Taka", hit("100 doge", coinCtx)?.result)
    }

    @Test
    fun tickersLongerThanThreeLettersResolve() {
        // The three-letter gate that fiat codes go through would have thrown
        // both of these away.
        assertEquals("1,200.00 Taka", hit("10 USDT", coinCtx)?.result)
        assertEquals("2,400.00 Taka", hit("1 AVAX", coinCtx)?.result)
    }

    @Test
    fun tickersThatAreAlsoWordsNeedCapitals() {
        for (typed in listOf("3 link", "1 dot")) {
            assertNull("\"$typed\" is a sentence, not a price", hit(typed, coinCtx))
        }
        assertEquals("4,500.00 Taka", hit("3 LINK", coinCtx)?.result)
        assertEquals("480.00 Taka", hit("1 DOT", coinCtx)?.result)
    }

    @Test
    fun tickersThatAreNoWordAtAllReadInLowerCase() {
        for (typed in listOf("1 btc", "1 eth", "1 doge", "1 usdt")) {
            assertNotNull("no hit for \"$typed\"", hit(typed, coinCtx))
        }
    }

    @Test
    fun satsAreAHundredMillionthOfABitcoin() {
        val h = hit("100000 sats", coinCtx)
        assertEquals("8,000.00 Taka", h?.result)
        // The chip echoes what was typed, not 100,000 whole bitcoin.
        assertEquals("100000 sats", h?.query)
    }

    @Test
    fun aCoinPendsWhileOnlyTheCurrencyTableIsLoaded() {
        // The regression this guards: fiat rates arriving used to make the
        // coin chip disappear instead of waiting for the coin table.
        val h = hit("1 btc")
        assertEquals(SmartSuggest.Kind.CURRENCY, h?.kind)
        assertTrue("should be waiting on the coin table", h!!.pending)
        assertTrue("the caller has to know to fetch coins", h.pendingCrypto)
        assertNull(h.result)
    }

    @Test
    fun aCoinIsSilentWhenCoinsAreOffOrTheSourceIsDown() {
        assertNull(hit("1 btc", coinCtx.copy(cryptoEnabled = false)))
        // Rates are loaded but carry no coins and the source failed: give up
        // rather than spin on every keystroke.
        assertNull(hit("1 btc", ctx.copy(cryptoUnavailable = true)))
    }

    @Test
    fun theUsersOwnTickerSetReplacesTheDefaults() {
        val onlyBitcoin = coinCtx.copy(cryptoTickers = setOf("BTC"))
        assertNotNull(hit("1 btc", onlyBitcoin))
        assertNull(hit("100 doge", onlyBitcoin))
    }

    @Test
    fun aCoinTargetKeepsItsTickerAndItsDigits() {
        val toBitcoin = coinCtx.copy(currencyTo = "BTC")
        val h = hit("1000000 bdt", toBitcoin)
        // 1,000,000 BDT is 0.125 BTC — two decimals would have said "0.13",
        // and a smaller amount would have said "0.00".
        assertEquals("0.125 BTC", h?.result)
        assertEquals("0.000015 BTC", hit("120 bdt", toBitcoin)?.result)
    }

    @Test
    fun aCoinDecimalCountOverridesTheAutomaticDigits() {
        val fixed = coinCtx.copy(currencyTo = "BTC", cryptoDecimals = 4)
        assertEquals("0.1250 BTC", hit("1000000 bdt", fixed)?.result)
    }

    @Test
    fun noCoinTierEverRoundsAwayToZero() {
        val tiers = hit("120 bdt", coinCtx.copy(currencyTo = "BTC"))!!.tiers
        assertTrue(tiers.isNotEmpty())
        for (tier in tiers) {
            assertFalse("\"${tier.result}\" says nothing", tier.result.startsWith("0 "))
            assertFalse(tier.result.startsWith("~0 "))
        }
    }

    @Test
    fun aPairCodeThatLeftTheTableFallsBack() {
        // Coins were switched off while the saved pair still names one; the
        // chip converts into something else rather than dying.
        val h = hit("150 usd", ctx.copy(currencyTo = "BTC"))
        assertEquals("135.00 Euro", h?.result)
    }

    @Test
    fun noCoinTickerCollidesWithAKnownCurrency() {
        val fiat = CurrencyClient.names.keys + CurrencyClient.popular
        for (code in CryptoCatalog.defaultCodes) {
            assertFalse("$code is both a coin and a currency", code in fiat)
        }
    }

    @Test
    fun currencyResultFollowsTheLabelSetting() {
        val inr = ctx.copy(currencyTo = "INR")
        assertEquals("83.00 Rupee", hit("1 usd", inr)?.insert)
        val symbol = hit("1 usd", inr.copy(currencyLabel = CurrencyLabel.SYMBOL))!!
        assertEquals("₹83.00", symbol.insert)
        assertEquals("₹83.00", symbol.tiers.first().result)
        assertTrue("every tier keeps the symbol", symbol.tiers.all { it.result.contains('₹') })
        assertEquals("83.00 INR", hit("1 usd", inr.copy(currencyLabel = CurrencyLabel.CODE))?.insert)
    }

    @Test
    fun aSymbolLabelPutsTheTildeFirst() {
        val tiers = hit("1.25 eur", ctx.copy(currencyTo = "GBP", currencyLabel = CurrencyLabel.SYMBOL))!!.tiers
        assertTrue(tiers.map { it.result }.toString(), "~£1" in tiers.map { it.result })
    }

    @Test
    fun aSymbolLabelFallsBackToTheCodeWithoutASymbol() {
        val rates = CurrencyClient.Rates(base = "USD", rates = mapOf("USD" to 1.0, "SEK" to 10.0))
        val h = hit("1 usd", ctx.copy(rates = rates, currencyTo = "SEK", currencyLabel = CurrencyLabel.SYMBOL))
        assertEquals("10.00 SEK", h?.insert)
    }

    // ---- display tiers ----

    @Test
    fun theWidestTierEchoesTheWordTheUserTyped() {
        val tiers = hit("150 dollar")!!.tiers
        assertEquals("150 Dollar", tiers.first().query)
        assertEquals("18,000.00 Taka", tiers.first().result)
        // The insert never degrades with the display.
        assertEquals("18,000.00 Taka", hit("150 dollar")?.insert)
    }

    @Test
    fun aTypedSymbolStaysASymbolOnTheChip() {
        assertEquals("$150", hit("$150")!!.tiers.first().query)
        assertEquals("150€", hit("150€")!!.tiers.first().query)
    }

    @Test
    fun tiersShedZerosThenNamesThenCodes() {
        val tiers = hit("150 dollar")!!.tiers
        // ".00" goes first, then the name gives way to the symbol.
        assertTrue("18,000 Taka" in tiers.map { it.result })
        assertEquals("৳18,000", tiers.last().result)
        assertTrue("the digits tier is a last resort", tiers.last().lastResort)
        assertEquals("$150", tiers.last().query)
    }

    @Test
    fun aSpelledOutAmountOnlyFlattensToDigitsAsALastResort() {
        val tiers = hit("1 thousand 500 dollars")!!.tiers
        assertEquals("1 thousand 500 Dollars", tiers.first().query)
        assertFalse(tiers.first().lastResort)
        val resort = tiers.first { it.lastResort }
        assertEquals("1500 USD", resort.query)
    }

    @Test
    fun aRoundingThatMovesTheNumberWearsATilde() {
        // 5 BDT is about 0.0417 USD; rounding to a whole unit is a real lie.
        val tiers = hit("5 bdt")!!.tiers
        assertTrue(tiers.any { it.result.startsWith("~") })
        // 150 USD is exactly 18,000 BDT; no tilde anywhere.
        assertTrue(hit("150 usd")!!.tiers.none { it.result.startsWith("~") })
    }

    @Test
    fun calcOffersARoundedPreviewTier() {
        val tiers = hit("1/3")!!.tiers
        assertEquals("0.3333", tiers.first().result)
        assertEquals("~0.33", tiers.last().result)
        // Exact sums have nothing to round away.
        assertEquals(1, hit("12*4")!!.tiers.size)
    }

    @Test
    fun aSecondSumOnTheSameLineIsStillRead() {
        // The answer to the first sum sits in the character class the second
        // one is spelled with, so without looking past it "60 5*5" is all the
        // scanner sees and the chip goes quiet for the rest of the line.
        for (typed in listOf(
            "12*5=60 5*5=",
            "12*5=60  5*5=",
            "12*5=60. 5*5=",
            "12*5=60, 5*5=",
            "12*5=60 and 5*5=",
        )) {
            val h = hit(typed)
            assertNotNull("no hit for \"$typed\"", h)
            assertEquals(typed, SmartSuggest.Kind.CALC, h!!.kind)
            assertEquals(typed, "5*5", h.query)
            assertEquals(typed, "25", h.result)
            assertEquals(typed, 0, h.replaceSpan)
        }
        // Without the "=" the span still covers only the second expression.
        val open = hit("12*5=60  5*5")!!
        assertEquals("5*5", open.query)
        assertEquals(3, open.replaceSpan)
    }

    @Test
    fun theWholeExpressionStillWinsOverItsTail() {
        // Trying later starts must not shorten a sum that reads fine as typed.
        val h = hit("12 * 4 + 2")!!
        assertEquals("12 * 4 + 2", h.query)
        assertEquals("50", h.result)
    }

    @Test
    fun anAnswerFollowedByALoneNumberRaisesNothing() {
        assertNull(hit("1+1=2 3"))
        assertNull(hit("12*5=60"))
    }

    // ---- units ----

    @Test
    fun unitsReadSpacedAndGlued() {
        for (typed in listOf("1ft", "1 ft", "1 foot", "1 feet")) {
            val h = hit(typed)
            assertNotNull("no hit for \"$typed\"", h)
            assertEquals(typed, SmartSuggest.Kind.UNIT, h!!.kind)
            assertEquals(typed, "0.3048 m", h.result)
        }
    }

    @Test
    fun aUnitToAnswerInCanBeNamed() {
        for (typed in listOf("1 mile in cm", "1 mile to cm", "1 mi into centimetres", "1 Mile In CM")) {
            val h = hit(typed)
            assertEquals(typed, SmartSuggest.Kind.UNIT, h?.kind)
            assertEquals(typed, "160934.4 cm", h?.result)
            // The whole phrase is what the chip replaces.
            assertEquals(typed, typed.length, h?.replaceSpan)
        }
        assertEquals("86 °F", hit("30c to f")?.result)
        // A second unit that measures something else is no answer.
        assertNotEquals(SmartSuggest.Kind.UNIT, hit("1 mile in kg")?.kind)
    }

    @Test
    fun aSumInBracketsConvertsWithItsUnit() {
        // #1536: the brackets are worked out, then converted as a typed amount.
        for (typed in listOf("(5 * 5)m in cm", "(5*5)m to cm", "(20 + 5) m in cm")) {
            val h = hit(typed)
            assertEquals(typed, SmartSuggest.Kind.UNIT, h?.kind)
            assertEquals(typed, "2500 cm", h?.result)
            assertEquals(typed, typed.length, h?.replaceSpan)
        }
        assertEquals(SmartSuggest.Kind.UNIT, hit("(5 * 5)m")?.kind)
        // A number in brackets is a list item, and a function's brackets are the function's.
        assertNotEquals(SmartSuggest.Kind.UNIT, hit("(1)st")?.kind)
        assertNotEquals(SmartSuggest.Kind.UNIT, hit("max(2, 3)m")?.kind)
    }

    @Test
    fun centilitresConvert() {
        assertEquals("33 cL", hit("330 ml in cl")?.result)
    }

    @Test
    fun unitChipCarriesEverythingTheConverterNeeds() {
        val prefill = hit("72kg")?.prefill as? ToolPrefill.Units
        assertEquals("Mass", prefill?.category)
        assertEquals("kg", prefill?.from)
        assertEquals("lb", prefill?.to)
        assertEquals("72", prefill?.value)
    }

    @Test
    fun theLastUsedPairWinsOverTheBuiltInPartner() {
        val h = hit("1 km", ctx.copy(unitLast = "Length|km|ft"))
        assertEquals("Length|km|ft", "3280 ft 10.08 in", h?.result)
    }

    @Test
    fun oneLetterUnitsNeedToBeGluedToTheNumber() {
        // "30c" is a temperature; "30 c" is prose that happens to end in a letter.
        assertEquals(SmartSuggest.Kind.UNIT, hit("30c")?.kind)
        assertNull(hit("about 30 c"))
        assertNull(hit("meet me in 5 in"))
    }

    @Test
    fun temperatureCrossesTheOffsetCorrectly() {
        assertEquals("86 °F", hit("30c")?.result)
    }

    @Test
    fun aTemperatureReadsItsMinus() {
        // Telegram 14712: "-12C" was answered as 12 °C.
        for (typed in listOf("-12C", "−12C", "-12 °C")) {
            val h = hit("it's $typed")
            assertEquals(typed, "10.4 °F", h?.result)
            assertEquals(typed, typed.length, h?.replaceSpan)
            assertEquals(typed, "-12", (h?.prefill as? ToolPrefill.Units)?.value)
        }
        assertEquals("10.4 °F", hit("-12c to f")?.result)
        assertEquals("-12c to f".length, hit("-12c to f")?.replaceSpan)
        assertEquals("-40 °F", hit("(-40C")?.result)
        assertEquals("-12C", hit("-12C")!!.tiers.first().query)
        // A hyphen between two numbers is a range, and a length has no sign.
        assertEquals("53.6 °F", hit("10-12C")?.result)
        assertEquals("12C".length, hit("10-12C")?.replaceSpan)
        assertEquals(hit("5 km")?.result, hit("-5 km")?.result)
    }

    @Test
    fun aSumOffersItsOtherAnswerToo() {
        // Telegram 14800: the answer alone, or the sum with its answer.
        val plain = hit("so 2+4")!!
        assertEquals("6", plain.insert)
        assertEquals(SmartSuggest.OtherAnswer("=6", "2+4=6", "2+4".length), plain.other)
        assertEquals("2 + 4 = 6", hit("2 + 4")!!.other?.insert)
        // After a typed "=" the face adds the answer, and the other is it alone.
        val asked = hit("so 2+4=")!!
        assertEquals(0, asked.replaceSpan)
        assertEquals(SmartSuggest.OtherAnswer("6", "6", "2+4=".length), asked.other)
        assertNull(hit("30c")!!.other)
    }

    @Test
    fun unitsReadSpelledOutMagnitudesLikeCurrencyDoes() {
        val h = hit("1 thousand miles")
        assertEquals(SmartSuggest.Kind.UNIT, h?.kind)
        assertEquals("1609.344 km", h?.result)
        assertEquals("1 thousand miles".length, h?.replaceSpan)
        assertEquals("1000", (h?.prefill as? ToolPrefill.Units)?.value)
        // "2 lakh km" and friends scale the same way.
        assertEquals(SmartSuggest.Kind.UNIT, hit("2 lakh km")?.kind)
    }

    @Test
    fun theMagnitudeLettersStayOutOfUnits() {
        // "5m" is five metres, never five million of anything.
        assertEquals("16 ft 4.85 in", hit("5m")?.result)
    }

    @Test
    fun aUnitAmountOnlySpendsTheNumbersThatBelongToIt() {
        val h = hit("in 2020 500 miles")
        assertEquals("500 miles".length, h?.replaceSpan)
        assertEquals("804.672 km", h?.result)
    }

    @Test
    fun unitTiersMirrorTheCurrencyLadder() {
        val tiers = hit("1 thousand miles")!!.tiers
        assertEquals("1 thousand miles", tiers.first().query)
        assertEquals("1609.344 km", tiers.first().result)
        val resort = tiers.first { it.lastResort }
        assertEquals("1000 mi", resort.query)
        assertEquals("1609 km", resort.result)
    }

    @Test
    fun unitResultsDegradeThroughTwoDecimalsToWholeUnits() {
        assertEquals(
            listOf("1.6093 km", "1.61 km", "~2 km"),
            hit("1 mi")!!.tiers.map { it.result },
        )
    }

    @Test
    fun feetComeBackWithTheirInches() {
        // A metre is 3 ft 3.37 in to anybody who measures in feet; the plain
        // decimal is a number, not a length.
        assertEquals("3 ft 3.37 in", hit("1m")?.result)
        assertEquals("3 ft 3.37 in", hit("1 m")?.result)
        // The chip inserts what it shows, units and all.
        assertEquals("3 ft 3.37 in", hit("1m")?.insert)
        // Off, it is the decimal it always was.
        assertEquals("3.2808 ft", hit("1m", ctx.copy(compoundUnits = false))?.result)
    }

    @Test
    fun aSpelledOutUnitIsAnsweredInWords() {
        assertEquals("3 feet 3.37 inches", hit("1 meter")?.result)
        assertEquals("3 feet 3.37 inches", hit("1 metre")?.result)
        // A symbol asked the question, so a symbol answers it.
        assertEquals("3 ft 3.37 in", hit("1m")?.result)
    }

    @Test
    fun compoundResultsDegradeThroughSymbolsToPrimes() {
        assertEquals(
            listOf("3 ft 3.37 in", "~3 ft 3 in", "~3'3\""),
            hit("1m")!!.tiers.map { it.result },
        )
        // Spelled out, the names go first and are the first thing given up.
        assertEquals(
            listOf("3 feet 3.37 inches", "3 ft 3.37 in", "~3 ft 3 in", "~3 ft 3 in", "~3'3\""),
            hit("1 meter")!!.tiers.map { it.result },
        )
        assertEquals(
            listOf("1 meter", "1 meter", "1 meter", "1 m", "1 m"),
            hit("1 meter")!!.tiers.map { it.query },
        )
    }

    @Test
    fun aSpelledOutUnitShrinksToItsSymbolBeforeDigits() {
        val mid = hit("1 thousand miles")!!.tiers.first { it.query == "1 thousand mi" }
        assertFalse("symbol tier comes before the digits tier", mid.lastResort)
        // A symbol that is not shorter never replaces the typed unit:
        // "30c" must not widen into "30 °C".
        assertTrue(hit("30c")!!.tiers.none { it.query == "30 °C" })
    }

    // ---- arithmetic ----

    @Test
    fun sumsAreOfferedWithTheirResult() {
        assertEquals("48", hit("12*4")?.result)
        assertEquals("4", hit("2+2")?.result)
        assertEquals("3.5", hit("(3+4)/2")?.result)
        assertEquals(SmartSuggest.Kind.CALC, hit("12 × 4")?.kind)
    }

    @Test
    fun trailingEqualsAppendsInsteadOfReplacing() {
        val h = hit("12*4=")
        assertEquals("48", h?.result)
        assertEquals("nothing should be deleted after an explicit =", 0, h?.replaceSpan)
    }

    @Test
    fun datesAndPhoneNumbersAreNotSums() {
        assertNull(hit("12/04"))
        assertNull(hit("2024-07"))
        assertNull(hit("555-1234"))
        assertNull(hit("12/04/2025"))
        // Unless the user asks outright.
        assertEquals("3", hit("12/4=")?.result)
    }

    @Test
    fun numbersInsideALinkAreNotSums() {
        assertNull(hit("https://www.nature.com/articles/d41586-026-03638-3"))
        // The window has cut the scheme off; the domain and path still say link.
        assertNull(hit("see nature.com/articles/d41586-026-03638-3"))
        assertNull(hit("example.org?page=2+3"))
        assertNull(hit("wiki/item-12-4"))
        // A sum typed after a link, as its own word, still gets its chip.
        assertEquals("8", hit("https://example.com 12-4")?.result)
        assertEquals("3", hit("12/4")?.result)
    }

    @Test
    fun aShortSubtractionIsASumWithoutTheEquals() {
        // #545
        assertEquals("8", hit("12-4")?.result)
        assertEquals("75", hit("100-25")?.result)
        assertNull(hit("2024-25"))
    }

    @Test
    fun aSpacedDashIsASum() {
        assertEquals("-4099", hit("466 - 4565")?.result)
        assertEquals("1500", hit("2000 - 500")?.result)
        assertNull("a run of years", hit("2020 - 2024"))
        assertEquals("36", hit("2026 - 1990")?.result)
    }

    @Test
    fun thePhonesCountryDecidesWhatIsAPhoneNumber() {
        val asset = listOf("src/main/assets", "app/src/main/assets").map { java.io.File(it, PhoneMetadata.ASSET) }.first { it.exists() }
        val table = PhoneMetadata.parse(asset.readText())
        try {
            PhoneNumbers.install(table, "BD")
            assertEquals("-4099", hit("466-4565")?.result)
            assertEquals("1200", hit("1500-300")?.result)
            assertNull(hit("1711-123456"))
            assertNull("a season", hit("2024-25"))
            assertNull("a month", hit("2024-7"))
            PhoneNumbers.install(table, "US")
            assertNull(hit("466-4565"))
            assertNull(hit("212-555-2368"))
            assertEquals("1200", hit("1500-300")?.result)
            assertEquals("-4099", hit("466 - 4565")?.result)
        } finally {
            PhoneNumbers.install(null, null)
        }
    }

    @Test
    fun aPlainDivisionIsASumOfItsOwn() {
        assertEquals("0.5", hit("1/2")?.result)
        assertEquals("3", hit("12/4")?.result)
        assertEquals("1/2".length, hit("1/2")?.replaceSpan)
    }

    @Test
    fun countingOperatorsAreOffered() {
        assertEquals("60", hit("5p3")?.result)
        assertEquals("6", hit("4c2")?.result)
        assertEquals("120", hit("10C3")?.result)
        assertEquals(SmartSuggest.Kind.CALC, hit("5P3")?.kind)
    }

    @Test
    fun aFactorialIsOffered() {
        // #1536
        assertEquals("5040", hit("7!")?.result)
        assertEquals("7!".length, hit("7!")?.replaceSpan)
        assertEquals("7! ".length, hit("7! ")?.replaceSpan)
        assertEquals("5040", hit("the kids\n7!")?.result)
        assertEquals("20", hit("5!/3!")?.result)
        assertEquals("9", hit("3!+3")?.result)
        assertEquals("5040", hit("(3+4)!")?.result)
        // After another sum, not after words.
        assertEquals("6", hit("7!=5040 3!")?.result)
        // Other operators, or a second factorial, say it is a sum in a sentence too.
        assertEquals("9", hit("so it is 3!+3")?.result)
        assertEquals("20", hit("so it is 5!/3!")?.result)
    }

    @Test
    fun anExclamationMarkAfterANumberIsNotAFactorial() {
        assertNull(hit("I am 7!"))
        assertNull(hit("I am 7! "))
        assertNull(hit("we won (3!)"))
        assertNull(hit("only $7!"))
        assertNull(hit("$7!"))
        assertNull(hit("it is 2+2!"))
        assertNull(hit("7!!"))
        assertNull(hit("wow!"))
        assertNull(hit("1,000!"))
        assertNull(hit("12/04/2025!"))
        assertNull(hit("12/04!"))
        assertNull(hit("555-1234!"))
        // Unless the user asks outright.
        val asked = hit("I am 7!=")
        assertEquals("5040", asked?.result)
        assertEquals(0, asked?.replaceSpan)
    }

    @Test
    fun aStrayLetterBesideANumberIsNotACount() {
        // The letters only count glued between two digits.
        assertNull(hit("page 5 c 2"))
        assertNull(hit("chapter 3 p"))
        // A lone "5c" is still a temperature.
        assertEquals(SmartSuggest.Kind.UNIT, hit("5c")?.kind)
        // r cannot be bigger than n.
        assertNull(hit("2c5"))
    }

    @Test
    fun bareNumbersAreNotSums() {
        assertNull(hit("150"))
        assertNull(hit("3.14"))
        assertNull(hit("-42"))
    }

    @Test
    fun aTrailingPercentIsAPercentageNotADivision() {
        assertNull(hit("100%"))
        assertNull(hit("up 50%"))
        // Mixed with another operator it is arithmetic again — and an
        // added percentage is a share of the left side, so this is 50 + 5.
        assertEquals("55", hit("50+10%")?.result)
    }

    @Test
    fun rootsCountAsArithmeticEvenAtTheFront() {
        assertEquals("3", hit("√9")?.result)
    }

    @Test
    fun aTrailingSpaceStaysInsideTheSpan() {
        // The span has to cover the space too — deleting "expression.length"
        // characters would eat the space and leave the first digit behind.
        val h = hit("12*4 ")
        assertEquals("48", h?.result)
        assertEquals("12*4 ".length, h?.replaceSpan)
    }

    @Test
    fun aSumInsideASentenceStillOnlyReplacesTheSum() {
        val h = hit("the total is 12*4")
        assertEquals("48", h?.result)
        assertEquals("12*4".length, h?.replaceSpan)
    }

    // ---- tool keywords ----

    @Test
    fun keywordsOfferTheirTool() {
        val h = hit("wiki")
        assertEquals(SmartSuggest.Kind.TOOL, h?.kind)
        assertEquals(ToolbarTool.WIKIPEDIA, h?.tool)
        assertEquals("wiki".length, h?.replaceSpan)
        assertNull("a keyword chip only opens the tool", h?.insert)
    }

    @Test
    fun textEditingKeywordPreservesText() {
        val h = hit("edit")
        assertEquals(SmartSuggest.Kind.TOOL, h?.kind)
        assertEquals(ToolbarTool.TEXT_EDIT, h?.tool)
        assertEquals(0, h?.replaceSpan)
        assertNull("a keyword chip only opens the tool", h?.insert)
    }

    @Test
    fun keywordsOnlyFireOnTheWholeWord() {
        assertNull(hit("wikipedian"))
        assertEquals(ToolbarTool.WIKIPEDIA, hit("see wiki")?.tool)
    }

    @Test
    fun disabledToolsNeverOfferThemselves() {
        assertNull(hit("wiki", ctx.copy(enabledTools = listOf(ToolbarTool.EMOJI))))
    }

    @Test
    fun overridesReplaceTheDefaultsAndCanBeCleared() {
        val custom = SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, listOf("enc"))
        assertEquals(ToolbarTool.WIKIPEDIA, hit("enc", ctx.copy(keywordOverrides = custom))?.tool)
        assertNull(hit("wiki", ctx.copy(keywordOverrides = custom)))

        val silenced = SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, emptyList())
        assertNull(hit("wiki", ctx.copy(keywordOverrides = silenced)))
    }

    @Test
    fun aHanOrKanaKeywordCountsAtTheEndOfARun() {
        val h = hit("我的笔记", ctx)
        assertEquals(ToolbarTool.NOTES, h?.tool)
        assertEquals("笔记", h?.query)
        assertEquals("the keyword goes, the rest stays", 2, h?.replaceSpan)
        assertEquals(ToolbarTool.NOTES, hit("笔记", ctx)?.tool)
        assertEquals(ToolbarTool.NOTES, hit("このメモ", ctx)?.tool)
    }

    @Test
    fun theLongestKeywordAtTheEndOfARunWins() {
        assertEquals(ToolbarTool.IMAGE_SEARCH, hit("图片搜索", ctx)?.tool)
    }

    @Test
    fun aLatinKeywordStillHasToBeTheWholeWord() {
        assertNull(hit("keynote", ctx))
    }

    @Test
    fun writingBackTheDefaultsDropsTheOverride() {
        val defaults = SmartSuggest.defaultKeywords.getValue(ToolbarTool.WIKIPEDIA)
        val encoded = SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, defaults)
        assertEquals("", encoded)
    }

    @Test
    fun defaultKeywordsFollowTheScriptsTheUserTypes() {
        val none = SmartSuggest.KeywordScripts()
        assertEquals(listOf("translate"), SmartSuggest.defaultKeywordsFor(ToolbarTool.TRANSLATE, none))
        assertEquals(
            listOf("translate", "번역"),
            SmartSuggest.defaultKeywordsFor(ToolbarTool.TRANSLATE, SmartSuggest.KeywordScripts(hangul = true)),
        )
        val japanese = SmartSuggest.KeywordScripts(han = true, kana = true)
        assertTrue("QRコード" in SmartSuggest.defaultKeywordsFor(ToolbarTool.QR_GEN, japanese))
        assertTrue("큐알코드" !in SmartSuggest.defaultKeywordsFor(ToolbarTool.QR_GEN, japanese))
    }

    @Test
    fun aKeywordInAScriptNobodyTypesOffersNothing() {
        val latin = ctx.copy(keywordScripts = SmartSuggest.KeywordScripts())
        assertNull(hit("笔记", latin))
        assertNull(hit("我的笔记", latin))
        assertEquals(ToolbarTool.NOTES, hit("notes", latin)?.tool)
    }

    @Test
    fun writingBackTheShownDefaultsDropsTheOverride() {
        val none = SmartSuggest.KeywordScripts()
        val shown = SmartSuggest.defaultKeywordsFor(ToolbarTool.WIKIPEDIA, none)
        assertEquals("", SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, shown, none))
    }

    // ---- keyword case sensitivity ----

    @Test
    fun keywordsIgnoreCapitalsUntilAToolAsksForThem() {
        assertEquals(ToolbarTool.WIKIPEDIA, hit("Wiki")?.tool)
        assertEquals(ToolbarTool.WIKIPEDIA, hit("WIKI")?.tool)
    }

    @Test
    fun aCaseSensitiveToolOnlyAnswersToItsOwnSpelling() {
        val words = SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, listOf("Wiki"))
        val exact = SmartSuggest.encodeCaseSensitive(setOf(ToolbarTool.WIKIPEDIA))
        val context = ctx.copy(keywordOverrides = words, caseSensitiveKeywords = exact)
        assertEquals(ToolbarTool.WIKIPEDIA, hit("Wiki", context)?.tool)
        assertNull("lower case must not match a case-sensitive keyword", hit("wiki", context))
        assertNull("upper case must not match either", hit("WIKI", context))
    }

    @Test
    fun keywordsKeepTheCapitalsTheyWereSavedWith() {
        val encoded = SmartSuggest.withKeywords("", ToolbarTool.WIKIPEDIA, listOf("Wiki", "ENC"))
        assertEquals(listOf("Wiki", "ENC"), SmartSuggest.keywordsFor(ToolbarTool.WIKIPEDIA, encoded))
    }

    @Test
    fun caseSensitivityIsPerToolAndReversible() {
        val on = SmartSuggest.withCaseSensitive("", ToolbarTool.AI, sensitive = true)
        assertTrue(SmartSuggest.caseSensitiveKeyword(ToolbarTool.AI, on))
        assertFalse(SmartSuggest.caseSensitiveKeyword(ToolbarTool.WIKIPEDIA, on))

        val off = SmartSuggest.withCaseSensitive(on, ToolbarTool.AI, sensitive = false)
        assertEquals("", off)
    }

    // ---- gating and ordinary prose ----

    @Test
    fun eachKindCanBeTurnedOffOnItsOwn() {
        assertNull(hit("12*4", ctx.copy(calcEnabled = false)))
        assertNull(hit("150 usd", ctx.copy(currencyEnabled = false)))
        assertNull(hit("1 ft", ctx.copy(unitsEnabled = false)))
        assertNull(hit("wiki", ctx.copy(keywordsEnabled = false)))
    }

    @Test
    fun ordinaryTypingIsLeftAlone() {
        for (typed in listOf(
            "hello there", "see you at 5", "call me", "", "i have 2 cats",
            "version 1.2.3", "room 101", "he said so", "that that", "bye bye",
            "yesss", "hmm hmm",
        )) {
            assertNull("\"$typed\" should not raise a chip", hit(typed))
        }
    }

    // ---- spoken arithmetic ----

    @Test
    fun percentPhrasesComputeTheShare() {
        val of = hit("15% of 200")
        assertEquals(SmartSuggest.Kind.CALC, of?.kind)
        assertEquals("30", of?.result)
        assertEquals("15% of 200".length, of?.replaceSpan)
        assertEquals("30", hit("15% tip on 200")?.result)
        assertEquals("1200", hit("20% off 1500")?.result)
    }

    @Test
    fun splitPhrasesDivide() {
        assertEquals("1500", hit("split 4500 3 ways")?.result)
        assertEquals("1500", hit("split 4500 between 3")?.result)
        assertEquals("1500", hit("4500 split 3 ways")?.result)
        assertNull(hit("split 4500 0 ways"))
    }

    @Test
    fun calcPhraseOpensTheCalculatorWithAnEquivalentExpression() {
        val prefill = hit("15% of 200")?.prefill as? ToolPrefill.Calc
        assertEquals("15/100*200", prefill?.expression)
    }

    // ---- dates ----

    /** Monday, 10 August 2026. */
    private val monday = CalendarSystems.gregorianToJdn(2026, 8, 10)
    private val dateCtx = ctx.copy(todayJdn = monday)

    @Test
    fun datePhrasesResolveAgainstToday() {
        val h = hit("lets meet next friday", dateCtx)
        assertEquals(SmartSuggest.Kind.DATE, h?.kind)
        assertEquals("Fri, 14 Aug", h?.result)
        assertEquals("next friday (14 Aug)", h?.insert)
        assertEquals("next friday".length, h?.replaceSpan)
        assertEquals(ToolbarTool.CALENDAR, h?.tool)
        val prefill = h?.prefill as? ToolPrefill.Calendar
        assertEquals(2026, prefill?.year)
        assertEquals(8, prefill?.month)
        assertEquals(14, prefill?.day)
    }

    @Test
    fun tomorrowAnnotatesWithDayAndDate() {
        assertEquals("tomorrow (Tue 11 Aug)", hit("free tomorrow", dateCtx)?.insert)
    }

    @Test
    fun explicitDatesAnnotateTheWeekday() {
        assertEquals("aug 14 (Friday)", hit("lets do aug 14", dateCtx)?.insert)
    }

    // #1089: the user's own formats, and a hold stepping through them.
    @Test
    fun theUsersDateFormatIsShownAndWritten() {
        val iso = dateCtx.copy(dateFormats = listOf("yyyy-MM-dd", "d/M"))
        val first = hit("free tomorrow", iso)
        assertEquals("2026-08-11", first?.result)
        assertEquals("tomorrow (2026-08-11)", first?.insert)
        assertEquals(true, first?.moreFormats)
        assertEquals("tomorrow (11/8)", hit("free tomorrow", iso.copy(dateFormatStep = 1))?.insert)
        assertEquals("tomorrow (2026-08-11)", hit("free tomorrow", iso.copy(dateFormatStep = 2))?.insert)
    }

    @Test
    fun aDateFormatThatDoesNotReadKeepsTheChipsOwn() {
        val h = hit("free tomorrow", dateCtx.copy(dateFormats = listOf("yyyy-MM-dd ''q")))
        assertEquals("tomorrow (Tue 11 Aug)", h?.insert)
        assertEquals(false, h?.moreFormats)
    }

    @Test
    fun datesStayOffWithoutTodayOrTheirToggleOrTheTool() {
        assertNull(hit("free tomorrow"))
        assertNull(hit("free tomorrow", dateCtx.copy(dateChips = false)))
        assertNull(
            hit("free tomorrow", dateCtx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.CALENDAR)),
        )
    }

    // ---- lines from notes and clips ----

    /** A chip context with lines from a note and a clip (#1099), read with [extras]. */
    private fun withLines(vararg extras: NoteLineExtra) = dateCtx.copy(
        noteLines = NoteLines.build(
            listOf(
                NoteLineText("Plan", "tomorrow we paint the fence\nMeet tomorrow at the gate", id = 1),
                NoteLineText("Order", "Dear customer, thank you\nYour order is on its way", id = 2, clip = true),
            ),
            extras = extras.toSet(),
        ),
    )

    @Test
    fun aNoteLineRaisedByLessThanUsualGivesWayToAnAnswer() {
        val short = withLines(NoteLineExtra.ONE_WORD, NoteLineExtra.SHORT_START)
        assertEquals(SmartSuggest.Kind.DATE, hit("tomorrow", short)?.kind)
        val line = hit("tomorrow", short.copy(dateChips = false))
        assertEquals(SmartSuggest.Kind.NOTE_LINE, line?.kind)
        assertEquals("tomorrow we paint the fence", line?.insert)
        // Two words and ten characters come before a date, as they always have.
        for (context in listOf(short, withLines())) {
            assertEquals("Meet tomorrow at the gate", hit("meet tomorrow", context)?.insert)
        }
    }

    @Test
    fun oneWordRaisesNoNoteLineByDefault() {
        assertNull(hit("tomorrow", withLines().copy(dateChips = false))?.noteLine)
        assertEquals(SmartSuggest.Kind.DATE, hit("tomorrow", withLines())?.kind)
        assertNull(hit("free tomorrow", dateCtx)?.noteLine)
    }

    @Test
    fun aNoteLineChipOpensTheToolItsLineIsFrom() {
        val note = hit("meet tomorrow at", withLines())
        assertEquals(ToolbarTool.NOTES, note?.tool)
        assertEquals(false, note?.noteLine?.clip)
        assertEquals(1, note?.noteLine?.line)
        val clip = hit("dear customer", withLines())
        assertEquals(ToolbarTool.CLIPBOARD, clip?.tool)
        assertEquals(true, clip?.noteLine?.clip)
        assertEquals("Dear customer, thank you", clip?.insert)
    }

    @Test
    fun aNoteLineChipGoesOnFromTheLineItPutIn() {
        val lines = NoteLines.build(listOf(NoteLineText("Song", "Sing along with me\nOh\nHey\nOh\nGoodbye", id = 1)))
        val context = ctx.copy(noteLines = lines)
        val spot = hit("sing along", context)!!.noteLine!!
        assertNull(hit("Oh", context)?.noteLine)
        assertEquals("\nGoodbye", hit("Oh", context.copy(noteLineTaken = spot.at(3)))?.insert)
    }

    @Test
    fun onlyTheFaceOfALongNoteLineIsCut() {
        fun chip(line: String): SmartSuggest.SmartHit {
            val lines = NoteLines.build(listOf(NoteLineText("Long", line, id = 1)))
            return hit("the long line", ctx.copy(noteLines = lines))!!
        }
        val fits = "The long line " + "x".repeat(386)
        assertEquals(400, fits.length)
        assertEquals(fits, chip(fits).result)

        val long = "The long line " + "x".repeat(5_000)
        val cut = chip(long)
        assertEquals(long.take(400) + "…", cut.result)
        assertTrue(cut.tiers.isNotEmpty())
        assertTrue(cut.tiers.all { it.result == cut.result })
        assertEquals(long, cut.insert)
        assertEquals("the long line".length, cut.replaceSpan)
    }

    @Test
    fun sumsStillOutrankDates() {
        // "12/4" is a division (or a fraction) before it is ever a date.
        assertEquals(SmartSuggest.Kind.CALC, hit("12/4", dateCtx)?.kind)
    }

    // ---- weather ----

    private fun weatherInfo(
        tomorrowHigh: Double? = 29.5,
    ) = WeatherInfo(
        temperatureC = 31.4, feelsLikeC = 38.2, humidityPercent = 78,
        windKmh = 11.5, windDirectionDeg = 135, pressureHpa = 1004.2,
        cloudCoverPercent = 75, precipitationMm = 0.4, weatherCode = 2,
        isDay = true, highC = 33.1, lowC = 27.0, uvIndexMax = 8.5,
        precipProbabilityPercent = 65, sunrise = "05:16", sunset = "18:49",
        fetchedAtMillis = 0L,
        tomorrowHighC = tomorrowHigh, tomorrowLowC = 24.2,
        tomorrowCode = 95, tomorrowPrecipProbabilityPercent = 80,
    )

    @Test
    fun weatherQuestionAnswersFromTheFetchedConditions() {
        val h = hit("will it rain", ctx.copy(weather = weatherInfo()))
        assertEquals(SmartSuggest.Kind.WEATHER, h?.kind)
        assertEquals("⛅ 31°C · 27–33°C · ☔65%", h?.result)
        assertNull(h?.insert)
        assertEquals(0, h?.replaceSpan)
    }

    @Test
    fun weatherTomorrowUsesTheSecondForecastDay() {
        val h = hit("will it rain tomorrow", ctx.copy(weather = weatherInfo()))
        assertEquals("⛈️ 24–30°C · ☔80%", h?.result)
        // Without a second day there is nothing truthful to say.
        assertNull(hit("will it rain tomorrow", ctx.copy(weather = weatherInfo(tomorrowHigh = null))))
    }

    @Test
    fun weatherWithoutDataPendsOnlyWhenALocationExists() {
        val pending = hit("will it rain", ctx.copy(weatherAvailable = true))
        assertEquals(true, pending?.pendingWeather)
        assertNull(pending?.result)
        assertNull(hit("will it rain", ctx.copy(weatherAvailable = false)))
    }

    @Test
    fun fahrenheitFollowsTheSetting() {
        val h = hit("will it rain", ctx.copy(weather = weatherInfo(), weatherFahrenheit = true))
        assertEquals("⛅ 89°F · 81–92°F · ☔65%", h?.result)
    }

    // ---- lookups ----

    @Test
    fun defineOffersTheDictionaryWithTheWord() {
        val h = hit("define serendipity")
        assertEquals(SmartSuggest.Kind.LOOKUP, h?.kind)
        assertEquals(ToolbarTool.DICTIONARY, h?.tool)
        assertEquals("serendipity", h?.query)
        assertEquals(ToolPrefill.Lookup("serendipity"), h?.prefill)
        assertEquals(0, h?.replaceSpan)
        assertEquals("ubiquitous", hit("what does ubiquitous mean")?.query)
    }

    @Test
    fun whoIsOffersWikipediaWithTheTerm() {
        val h = hit("who is nikola tesla")
        assertEquals(ToolbarTool.WIKIPEDIA, h?.tool)
        assertEquals("nikola tesla", h?.query)
        assertEquals("who was napoleon?", "napoleon", hit("who was napoleon?")?.query)
    }

    @Test
    fun halfSaidQuestionsWaitForTheNoun() {
        assertNull(hit("what is the"))
        assertNull(hit("what is it"))
    }

    // ---- intents ----

    @Test
    fun sayingItInAnotherLanguageHintsTheTranslator() {
        val h = hit("how do you say")
        assertEquals(SmartSuggest.Kind.INTENT, h?.kind)
        assertEquals(ToolbarTool.TRANSLATE, h?.tool)
        assertEquals(0, h?.replaceSpan)
        assertEquals(ToolbarTool.TRANSLATE, hit("in spanish")?.tool)
    }

    @Test
    fun celebrationsOfferAGifSearch() {
        val h = hit("happy birthday")
        assertEquals(SmartSuggest.Kind.INTENT, h?.kind)
        assertEquals(ToolbarTool.GIF, h?.tool)
        assertEquals(ToolPrefill.Gif("happy birthday"), h?.prefill)
        // Trailing punctuation and emoji do not hide the phrase.
        assertEquals(ToolPrefill.Gif("congratulations"), hit("congrats!! 🎉")?.prefill)
        // Bengali greetings search in English, where the GIF catalogs live.
        assertEquals(ToolPrefill.Gif("eid mubarak"), hit("ঈদ মোবারক")?.prefill)
    }

    @Test
    fun gifsFallBackToStickersAndRespectTheirToggle() {
        val noGif = ctx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.GIF)
        assertEquals(ToolbarTool.STICKER, hit("happy birthday", noGif)?.tool)
        assertNull(hit("happy birthday", ctx.copy(gifChips = false)))
    }

    @Test
    fun intentAndLookupFamiliesCanBeTurnedOff() {
        assertNull(hit("how do you say", ctx.copy(intentChips = false)))
        assertNull(hit("define serendipity", ctx.copy(lookupChips = false)))
        assertNull(hit("will it rain", ctx.copy(weatherChips = false, weather = weatherInfo())))
    }

    @Test
    fun intentChipsRespectTheToolBeingEnabled() {
        val noTranslate = ctx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.TRANSLATE)
        assertNull(hit("how do you say", noTranslate))
    }

    @Test
    fun wordsBeforeAPlaceOfferTheLocationTool() {
        // #350: the chip opens the tool and keeps the words.
        for (text in listOf("I'm at ", "I’m at", "sending my location", "here is my current location:", "this is where I am")) {
            val h = hit(text)
            assertEquals(text, SmartSuggest.Kind.INTENT, h?.kind)
            assertEquals(text, ToolbarTool.LOCATION, h?.tool)
            assertEquals(text, 0, h?.replaceSpan)
        }
        // A word that only ends the same way is not the phrase.
        assertNull(hit("whim at"))
        assertNull(hit("I'm at", ctx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.LOCATION)))
    }

    // ---- repeated text ----

    @Test
    fun theSameTextThreeTimesOffersTheRepeatTool() {
        val h = hit("no no no")
        assertEquals(SmartSuggest.Kind.REPEAT, h?.kind)
        assertEquals(ToolbarTool.TEXT_REPEAT, h?.tool)
        assertEquals("no", h?.query)
        assertEquals("3", h?.result)
        assertNull(h?.insert)
        // The text stays; the tool decides what happens to the copies.
        assertEquals(0, h?.replaceSpan)
        assertEquals(ToolPrefill.TextRepeat("no", " ", 3, 8), h?.prefill)
        // The count follows the typing, and so does the separator.
        assertEquals("4", hit("no no no no ")?.result)
        assertEquals(ToolPrefill.TextRepeat("ok", "\n", 3, 8), hit("ok\nok\nok")?.prefill)
        assertEquals(ToolPrefill.TextRepeat("ha", "", 3, 6), hit("hahaha")?.prefill)
        assertEquals("😂", hit("😂 😂 😂")?.query)
    }

    @Test
    fun repeatsStayQuietForShortRunsAndStretchedGlyphs() {
        for (typed in listOf("no no", "haha", "!!!!!!", "😂😂😂", "aaaaaa", "no no no x", "xhahaha")) {
            assertNull("\"$typed\" should not raise a repeat chip", hit(typed))
        }
        // The threshold is a setting.
        assertEquals(SmartSuggest.Kind.REPEAT, hit("no no", ctx.copy(repeatAfter = 2))?.kind)
        assertNull(hit("no no no", ctx.copy(repeatAfter = 4)))
    }

    @Test
    fun repeatsRespectTheirSwitchesAndRetire() {
        assertNull(hit("no no no", ctx.copy(repeatChips = false)))
        assertNull(hit("no no no", ctx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.TEXT_REPEAT)))
        assertNull(hit("No No No", ctx.copy(repeatRetired = setOf("no"))))
        assertEquals(SmartSuggest.Kind.REPEAT, hit("ok ok ok", ctx.copy(repeatRetired = setOf("no")))?.kind)
    }

    @Test
    fun repeatsLoseToKeywordsAndWinOverNames() {
        // "wiki wiki wiki" is still a keyword being typed.
        assertEquals(SmartSuggest.Kind.TOOL, hit("wiki wiki wiki")?.kind)
        val book = ContactPhones.from(listOf(ContactPhones.Entry("Mom", "01711-000000", contactId = 1)))
        assertEquals(SmartSuggest.Kind.REPEAT, hit("Mom Mom Mom", ctx.copy(contacts = book))?.kind)
        assertEquals(SmartSuggest.Kind.CONTACT, hit("Mom", ctx.copy(contacts = book))?.kind)
    }

    @Test
    fun aCutOffWindowDoesNotCountItsFirstCopy() {
        // Sixteen copies fill the 48-char window exactly; one more character in
        // front cuts the window inside the run, and the copy at its edge is doubted.
        val copies = "no ".repeat(16)
        assertEquals("16", hit(copies)?.result)
        assertEquals("15", hit("x$copies")?.result)
    }

    // ---- the tools behind each family (#176) ----

    /** A trigger per family, with the context its chip shows in while every tool is on. */
    private fun familyTrigger(family: SmartSuggest.Family): Pair<String, SmartSuggest.Context> = when (family) {
        SmartSuggest.Family.CALC -> "12*4" to ctx
        SmartSuggest.Family.CURRENCY -> "150 usd" to ctx
        SmartSuggest.Family.UNITS -> "1 ft" to ctx
        SmartSuggest.Family.NUMBERS -> "1234567" to ctx
        SmartSuggest.Family.DATES -> "free tomorrow" to dateCtx
        SmartSuggest.Family.WEATHER -> "will it rain" to ctx.copy(weather = weatherInfo())
        SmartSuggest.Family.LOOKUPS -> "define serendipity" to ctx
        SmartSuggest.Family.TRANSLATE -> "how do you say" to ctx
        SmartSuggest.Family.GIFS -> "happy birthday" to ctx
        SmartSuggest.Family.REPEATS -> "no no no" to ctx
    }

    @Test
    fun everyFamilyNamesTheToolsItsDetectorNeeds() {
        // The settings banner trusts toolsFor; a detector that checks another
        // tool would make it tell the user to turn on the wrong one.
        for (family in SmartSuggest.Family.entries) {
            val (text, on) = familyTrigger(family)
            assertNotNull("$family: no chip for \"$text\" with every tool on", hit(text, on))
            val off = on.copy(enabledTools = ToolbarTool.entries - SmartSuggest.toolsFor(family).flatten().toSet())
            if (SmartSuggest.answersWithoutTool(family)) {
                assertNotNull("$family: an answer chip types without its tool", hit(text, off))
            } else {
                assertNull("$family: chip still shows with its tools off", hit(text, off))
            }
        }
    }

    @Test
    fun missingToolsNamesOneToolPerJobNothingCanDo() {
        val all = ToolbarTool.entries
        assertEquals(emptyList<ToolbarTool>(), SmartSuggest.missingTools(SmartSuggest.Family.LOOKUPS, all))
        assertEquals(
            listOf(ToolbarTool.WIKIPEDIA),
            SmartSuggest.missingTools(SmartSuggest.Family.LOOKUPS, all - ToolbarTool.WIKIPEDIA),
        )
        // Stickers still take a celebration, so GIFs off on its own is fine.
        assertEquals(emptyList<ToolbarTool>(), SmartSuggest.missingTools(SmartSuggest.Family.GIFS, all - ToolbarTool.GIF))
        val neither = all - ToolbarTool.GIF - ToolbarTool.STICKER
        assertEquals(listOf(ToolbarTool.GIF), SmartSuggest.missingTools(SmartSuggest.Family.GIFS, neither))
        // A tool the build cannot turn on gives way to the next one in its job.
        assertEquals(
            listOf(ToolbarTool.STICKER),
            SmartSuggest.missingTools(SmartSuggest.Family.GIFS, neither, canTurnOn = { it != ToolbarTool.GIF }),
        )
    }

    // ---- number grouping ----

    private val bengaliDigits = "\u09E6\u09E7\u09E8\u09E9\u09EA\u09EB\u09EC\u09ED\u09EE\u09EF"

    @Test
    fun longNumbersAreOfferedGrouped() {
        val h = hit("1234567")
        assertEquals(SmartSuggest.Kind.NUMBER, h?.kind)
        assertEquals("1234567", h?.query)
        assertEquals("1,234,567", h?.result)
        assertEquals("1,234,567", h?.insert)
        assertEquals(7, h?.replaceSpan)
    }

    @Test
    fun groupingFollowsTheLanguageAndTheSetting() {
        val bangla = ctx.copy(numberLocale = "bn-BD")
        assertEquals("12,34,567", hit("1234567", bangla)?.result)
        assertEquals("1,00,000", hit("100000", bangla)?.result)
        // An explicit choice wins over the language either way round.
        assertEquals(
            "1,234,567",
            hit("1234567", bangla.copy(numberGrouping = NumberGrouping.WESTERN))?.result,
        )
        assertEquals(
            "12,34,567",
            hit("1234567", ctx.copy(numberGrouping = NumberGrouping.SOUTH_ASIAN))?.result,
        )
    }

    @Test
    fun theNumberSitsInsideASentence() {
        val h = hit("it cost me 1234567")
        assertEquals("1,234,567", h?.result)
        assertEquals(7, h?.replaceSpan)
    }

    @Test
    fun aDecimalPointCarriesItsFractionThrough() {
        val h = hit("1234567.89")
        assertEquals("1234567.89", h?.query)
        assertEquals("1,234,567.89", h?.result)
        assertEquals("1234567.89".length, h?.replaceSpan)
        assertEquals(ToolPrefill.Calc("1234567.89"), h?.prefill)
    }

    @Test
    fun shapesThatAreNotQuantitiesRaiseNothing() {
        for (typed in listOf(
            // Too short to be worth an offer, and years live here.
            "1234", "2025",
            // Identifiers wear a leading zero.
            "01712345678", "00012345",
            // Glued to something that changes what the digits mean.
            "abc12345", "v1.23456", "555-12345", "#1234567", "+8801712345",
            // A number that is already grouped.
            "1,234,567",
            // Long enough to be an account or a card, not an amount.
            "1234567890123456",
            // The digits are a fraction, not a quantity.
            "3.14159265",
        )) {
            assertNull("\"$typed\" should raise no number chip", hit(typed))
        }
        // A slash between numbers is a division the calculator already
        // answers; either way it is never read as one long number.
        assertEquals(SmartSuggest.Kind.CALC, hit("12/34567")?.kind)
    }

    @Test
    fun aMeaningfulNumberBeatsALongOne() {
        // Currency, units and sums all read the same digits and all say more.
        assertEquals(SmartSuggest.Kind.CURRENCY, hit("1234567 usd")?.kind)
        assertEquals(SmartSuggest.Kind.UNIT, hit("1234567 km")?.kind)
        assertEquals(SmartSuggest.Kind.CALC, hit("1234567*2")?.kind)
    }

    @Test
    fun theAnswerKeepsTheDigitsThatWereTyped() {
        val bangla = ctx.copy(numberLocale = "bn-BD", numberDigits = bengaliDigits)
        assertEquals(
            "\u09E7\u09E8,\u09E9\u09EA,\u09EB\u09EC\u09ED",
            hit("\u09E7\u09E8\u09E9\u09EA\u09EB\u09EC\u09ED", bangla)?.result,
        )
        // The same keyboard commits ASCII in a numeric field; the chip follows
        // what was typed rather than what the language would draw.
        assertEquals("12,34,567", hit("1234567", bangla)?.result)
    }

    @Test
    fun numberChipsCanBeTurnedOff() {
        assertNull(hit("1234567", ctx.copy(numberChips = false)))
    }
}

// ---- vocabulary nudges ----

class SmartSuggestVocabTest {

    private val abhor = com.wasimaster.wmkeyboard.core.vocab.VocabWord(
        word = "abhor",
        forms = listOf("abhors", "abhorred", "abhorring"),
        triggers = listOf(com.wasimaster.wmkeyboard.core.vocab.VocabTrigger("hate", listOf("hated", "hates", "hating"), 2.7)),
    )
    private val laconic = com.wasimaster.wmkeyboard.core.vocab.VocabWord(
        word = "laconic",
        triggers = listOf(com.wasimaster.wmkeyboard.core.vocab.VocabTrigger("brief", emptyList(), 0.8)),
    )
    private val index = com.wasimaster.wmkeyboard.core.vocab.VocabIndex.build(
        listOf(
            com.wasimaster.wmkeyboard.core.vocab.VocabPack(
                com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta(id = "ws1", name = "Word Smart 1"),
                listOf(abhor, laconic),
            ),
        ),
    )

    private val ctx = SmartSuggest.Context(
        calcEnabled = false, currencyEnabled = false, unitsEnabled = false,
        dateChips = false, weatherChips = false,
        enabledTools = ToolbarTool.entries,
        vocab = index,
    )

    private fun hit(text: String, context: SmartSuggest.Context = ctx) = SmartSuggest.detect(text, context)

    @Test
    fun plainWordOffersTheStrongerOne() {
        val h = hit("I really hate")
        assertEquals(SmartSuggest.Kind.VOCAB, h?.kind)
        assertEquals("hate", h?.query)
        assertEquals("abhor", h?.result)
        assertEquals("abhor", h?.insert)
        assertEquals(4, h?.replaceSpan)
        assertEquals(ToolPrefill.Vocab("abhor"), h?.prefill)
        assertEquals(ToolbarTool.VOCABULARY, h?.tool)
    }

    @Test
    fun chipSurvivesTheTrailingSeparators() {
        assertEquals("abhor ", hit("I hate ")?.insert)
        assertEquals(5, hit("I hate ")?.replaceSpan)
        assertEquals("abhor. ", hit("I hate. ")?.insert)
        assertNull("a new word began", hit("I hate. I"))
        assertNull(hit("I hate.  "))
    }

    @Test
    fun inflectionsAndCaseFollowTheTypedWord() {
        assertEquals("abhorred", hit("she hated")?.result)
        assertEquals("abhors", hit("he hates")?.result)
        assertEquals("Abhor", hit("Hate")?.result)
        assertEquals("Abhorring", hit("Hating")?.result)
    }

    @Test
    fun vocabularyWordItselfOpensOnly() {
        val h = hit("I abhor")
        assertEquals(SmartSuggest.Kind.VOCAB, h?.kind)
        assertNull(h?.result)
        assertNull(h?.insert)
        assertEquals(0, h?.replaceSpan)
        assertEquals(ToolPrefill.Vocab("abhor"), h?.prefill)
        assertEquals(ToolPrefill.Vocab("abhor"), hit("she abhorred")?.prefill)
        assertNull(hit("I abhor", ctx.copy(vocabSelfChips = false)))
    }

    @Test
    fun scopeAndRetirementFilter() {
        val learnt = ctx.copy(vocabLearnt = { it == "abhor" })
        assertNull("learnt words stop nudging", hit("hate", learnt))
        assertNotNull(hit("hate", learnt.copy(vocabScope = com.wasimaster.wmkeyboard.core.vocab.VocabNudgeScope.ALL)))
        assertNotNull(hit("hate", learnt.copy(vocabScope = com.wasimaster.wmkeyboard.core.vocab.VocabNudgeScope.LEARNT_ONLY)))
        assertNull(hit("brief", ctx.copy(vocabScope = com.wasimaster.wmkeyboard.core.vocab.VocabNudgeScope.LEARNT_ONLY)))
        assertNull(hit("hate", ctx.copy(vocabRetired = setOf("hate"))))
        assertNull(hit("hate", ctx.copy(vocabChips = false)))
        assertNull(hit("hate", ctx.copy(vocab = null)))
        assertNull(hit("hate", ctx.copy(enabledTools = ToolbarTool.entries - ToolbarTool.VOCABULARY)))
    }

    @Test
    fun glossesInYourLanguagesNudgeTheEnglishWord() {
        val glossed = abhor.copy(
            translations = mapOf(
                "bn" to com.wasimaster.wmkeyboard.core.vocab.VocabTranslation(
                    w = listOf("ঘৃণা করা", "ঘৃণা"),
                    r = listOf("ghrina kora", "ghrina"),
                ),
            ),
        )
        val glossIndex = com.wasimaster.wmkeyboard.core.vocab.VocabIndex.build(
            listOf(com.wasimaster.wmkeyboard.core.vocab.VocabPack(com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta(id = "ws1"), listOf(glossed))),
            translationCodes = listOf("bn"),
        )
        val bengali = ctx.copy(vocab = glossIndex)
        assertEquals("abhor", hit("আমি ঘৃণা", bengali)?.result)
        assertEquals("ঘৃণা", hit("আমি ঘৃণা ", bengali)?.query)
        // The romanisation as typed on a phonetic layout, and the whole phrase.
        assertEquals("abhor", hit("ami ghrina", bengali)?.result)
        assertEquals("ঘৃণা করা", hit("আমি ঘৃণা করা.", bengali)?.query)
        assertEquals(ToolPrefill.Vocab("abhor"), hit("ami ghrina kora", bengali)?.prefill)
        // Every sensitivity lets a gloss through; a retired gloss does not.
        assertNotNull(hit("ghrina", bengali.copy(vocabMinGap = 2.0)))
        assertNull(hit("ghrina", bengali.copy(vocabRetired = setOf("ghrina"))))
        // Without the language asked for, the gloss is not a trigger.
        assertNull(hit("ami ghrina"))
    }

    @Test
    fun sensitivityThresholdsTheGap() {
        assertNotNull(hit("brief"))
        assertNull(hit("brief", ctx.copy(vocabMinGap = 1.0)))
        assertNotNull(hit("hate", ctx.copy(vocabMinGap = 2.0)))
    }

    @Test
    fun explicitTriggersOutrankTheNudge() {
        assertEquals(SmartSuggest.Kind.LOOKUP, hit("define hate")?.kind)
        assertEquals(SmartSuggest.Kind.TOOL, hit("vocab")?.kind)
        assertEquals(ToolbarTool.VOCABULARY, hit("vocabulary")?.tool)
        // "level" is a tool keyword and would also be a trigger if a pack listed it.
        val levelIndex = com.wasimaster.wmkeyboard.core.vocab.VocabIndex.build(
            listOf(
                com.wasimaster.wmkeyboard.core.vocab.VocabPack(
                    com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta(id = "p"),
                    listOf(
                        com.wasimaster.wmkeyboard.core.vocab.VocabWord(
                            "equanimity",
                            triggers = listOf(com.wasimaster.wmkeyboard.core.vocab.VocabTrigger("level", emptyList(), 3.0)),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(SmartSuggest.Kind.TOOL, hit("level", ctx.copy(vocab = levelIndex))?.kind)
    }
}
