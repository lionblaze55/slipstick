package io.github.lionblaze55.slipstick.engine

/*
 * The CONST and CONV lists. Their order is the number people type, so only add at the end.
 * The wiki page "Constants and conversions" lists the same, and a test checks that they agree.
 */

/** One entry of the CONST list. The first character of [symbol] is the letter, the rest is its subscript. */
class Constant(val symbol: String, val name: String, val value: Double)

/**
 * The 40 constants, in the calculator's own numbering, with CODATA 2022 values.
 * A calculator of this age holds older values, so the last digits can differ slightly.
 */
val CONSTANTS: List<Constant> = listOf(
    Constant("mp", "proton mass", 1.67262192595e-27),
    Constant("mn", "neutron mass", 1.67492750056e-27),
    Constant("me", "electron mass", 9.1093837139e-31),
    Constant("mμ", "muon mass", 1.883531627e-28),
    Constant("a0", "Bohr radius", 5.29177210544e-11),
    Constant("h", "Planck constant", 6.62607015e-34),
    Constant("μN", "nuclear magneton", 5.0507837393e-27),
    Constant("μB", "Bohr magneton", 9.2740100657e-24),
    Constant("ħ", "reduced Planck constant", 1.054571817646e-34),
    Constant("α", "fine-structure constant", 0.0072973525643),
    Constant("re", "classical electron radius", 2.8179403205e-15),
    Constant("λc", "Compton wavelength", 2.42631023538e-12),
    Constant("γp", "proton gyromagnetic ratio", 267522187.08),
    Constant("λcp", "proton Compton wavelength", 1.3214098536e-15),
    Constant("λcn", "neutron Compton wavelength", 1.31959090382e-15),
    Constant("R∞", "Rydberg constant", 10973731.56816),
    Constant("u", "atomic mass unit", 1.66053906892e-27),
    Constant("μp", "proton magnetic moment", 1.41060679545e-26),
    Constant("μe", "electron magnetic moment", -9.2847646917e-24),
    Constant("μn", "neutron magnetic moment", -9.6623653e-27),
    Constant("μμ", "muon magnetic moment", -4.4904483e-26),
    Constant("F", "Faraday constant", 96485.33212331),
    Constant("e", "elementary charge", 1.602176634e-19),
    Constant("NA", "Avogadro constant", 6.02214076e+23),
    Constant("k", "Boltzmann constant", 1.380649e-23),
    Constant("Vm", "molar volume of ideal gas", 0.02241396954501),
    Constant("R", "molar gas constant", 8.314462618153),
    Constant("c0", "speed of light in vacuum", 299792458.0),
    Constant("C1", "first radiation constant", 3.741771852193e-16),
    Constant("C2", "second radiation constant", 0.01438776877504),
    Constant("σ", "Stefan-Boltzmann constant", 5.670374419184e-08),
    Constant("ε0", "electric constant", 8.8541878188e-12),
    Constant("μ0", "magnetic constant", 1.25663706127e-06),
    Constant("Φ0", "magnetic flux quantum", 2.067833848462e-15),
    Constant("g", "standard acceleration of gravity", 9.80665),
    Constant("G0", "conductance quantum", 7.748091729864e-05),
    Constant("Z0", "impedance of vacuum", 376.730313412),
    Constant("t", "Celsius zero", 273.15),
    Constant("G", "gravitational constant", 6.6743e-11),
    Constant("atm", "standard atmosphere", 101325.0),
)

/** One entry of the CONV list: result = (value + [before]) * [factor] + [after]. */
class Conversion(val from: String, val to: String, val factor: Num, val before: Num = Num.ZERO, val after: Num = Num.ZERO)

/** Conversions come in pairs, so 01 is in to cm and 02 is cm to in. Every factor is an exact fraction or its inverse. */
val CONVERSIONS: List<Conversion> = buildList {
    fun pair(a: String, b: String, factor: String, over: String = "1") {
        val f = Ops.div(Num.parse(factor, 0), Num.parse(over, 0))
        add(Conversion(a, b, f))
        add(Conversion(b, a, Ops.div(Num.ONE, f)))
    }
    pair("in", "cm", "2.54")
    pair("ft", "m", "0.3048")
    pair("yd", "m", "0.9144")
    pair("mile", "km", "1.609344")
    pair("n mile", "m", "1852")
    pair("acre", "m²", "4046.8564224")
    pair("gal(US)", "L", "3.785411784")
    pair("gal(UK)", "L", "4.54609")
    pair("pc", "km", "30856775814913.7")
    pair("km/h", "m/s", "5", "18")
    pair("oz", "g", "28.349523125")
    pair("lb", "kg", "0.45359237")
    pair("atm", "Pa", "101325")
    pair("mmHg", "Pa", "101325", "760")
    pair("hp", "kW", "0.745699871582270")
    pair("kgf/cm²", "Pa", "98066.5")
    pair("kgf·m", "J", "9.80665")
    pair("lbf/in²", "kPa", "6.89475729316836")
    add(Conversion("°F", "°C", Num.of(5, 9), before = Num.of(-32)))
    add(Conversion("°C", "°F", Num.of(9, 5), after = Num.of(32)))
    add(Conversion("J", "cal", Ops.div(Num.ONE, Num.parse("4.1858", 0))))
    add(Conversion("cal", "J", Num.parse("4.1858", 0)))
}
