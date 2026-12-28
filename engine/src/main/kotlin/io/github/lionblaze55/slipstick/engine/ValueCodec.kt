package io.github.lionblaze55.slipstick.engine

/** Turns numbers into strings and back without losing their exact form. */
object ValueCodec {
    /** Real numbers are "decimal" or "decimal;pi;radicand:n/d,..."; complex numbers are "re&im". No spaces. */
    fun encode(v: Value): String = when (v) {
        is Num -> v.ex?.let { e -> "${v.v};${e.pi};" + e.terms.entries.joinToString(",") { (r, q) -> "$r:${q.n}/${q.d}" } } ?: "${v.v}"
        is Cplx -> encode(v.re) + "&" + encode(v.im)
        is PairValue -> encode(v.first)
        is Mat, is Vect -> "0.0"
    }

    fun decode(s: String): Value {
        if ('&' in s) return Cplx(decode(s.substringBefore('&')) as Num, decode(s.substringAfter('&')) as Num)
        val p = s.split(';')
        if (p.size < 3) return Num.raw(p[0].toDouble())
        var sum = Exact.ZERO
        for (t in p[2].split(',').filter { it.isNotEmpty() }) {
            val (r, q) = t.split(':')
            val (n, d) = q.split('/')
            val root = Exact.sqrt(Rat.of(r.toLong()))!!
            sum = sum.add(Exact.of(Rat.of(n.toBigInteger(), d.toBigInteger())).mul(root)!!)!!
        }
        repeat(maxOf(0, p[1].toInt())) { sum = sum.mul(Exact.PI)!! }
        repeat(maxOf(0, -p[1].toInt())) { sum = sum.mul(Exact.PI.inverse()!!)!! }
        return Num.of(sum)
    }
}
