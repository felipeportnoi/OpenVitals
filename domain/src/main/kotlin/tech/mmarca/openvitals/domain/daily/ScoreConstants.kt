package tech.mmarca.openvitals.domain.daily

/*
 * The numbers behind recovery and strain, all of them here.
 *
 * [StrainConstants] are constants.json of github.com/majcheradam/whoop-formulas
 * (MIT, commit 61f0854). [RecoveryConstants] belong to a form derived from that
 * project's and fitted again on public exports of 16 people. Both approximate
 * another product's scores and are not its formulas. See THIRD_PARTY_NOTICES.md.
 */

internal object RecoveryConstants {
    const val Intercept = 0.4752
    const val Sleep = 0.0751
    const val SleepBelow65 = 0.3958
    const val HrvOverMean = 1.7591
    const val HrvVs7NightsOverVariability = 0.3586
    const val LogHrvVariability = -0.3251
    const val HrvAboveUsual = 0.4788

    /** The least ln(HRV) is taken to vary from night to night. */
    const val MinVariability = 0.04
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
