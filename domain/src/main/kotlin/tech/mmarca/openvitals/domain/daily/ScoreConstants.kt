package tech.mmarca.openvitals.domain.daily

/*
 * The numbers behind recovery and strain, all of them here.
 *
 * [RecoveryConstants] and [StrainConstants] are constants.json of
 * github.com/majcheradam/whoop-formulas (MIT, commit 61f0854), fitted by its
 * author on one person's data. They approximate another product's scores and
 * are not its formulas. See THIRD_PARTY_NOTICES.md.
 */

internal object RecoveryConstants {
    const val Intercept = 0.630701
    const val HrvVs7Nights = 2.959245
    const val HrvVs7NightsSquared = 5.13287
    const val HrvVs30NightsSquared = 3.871758
    const val HrvVs30NightsOverVariability = 0.512569
    const val Median7BelowMedian30 = -1.217057
    const val LogHrvVariability = -0.62106
    const val Sleep = 0.196624
    const val SleepBelow65 = 0.197666
    const val SleepConsistency = -0.119744

    /** The consistency a night counts with when it has none of its own. */
    const val UnknownConsistency = 80.0
}

internal object StrainConstants {
    const val Floor = 3.756623
    const val LogFactor = 8.531223
    const val LoadFactor = 0.010644
    const val Steepness = 5.991151
    const val Threshold = 0.31265
    const val ThresholdSoftness = 0.015

    /**
     * The load of a minute of strength training on top of its heart rate, which stays low while the muscles
     * work: that of a minute at half the heart rate reserve, 1 by the curve above. This app's own choice.
     */
    const val StrengthLoadPerMinute = 1.0

    /** Past this a strength session adds no more: long ones are mostly rest between sets, or a timer left on. */
    const val MaxStrengthMinutes = 90.0
}
