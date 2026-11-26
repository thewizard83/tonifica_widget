/// Calcolo dei promemoria delle sedute (logica pura, senza piattaforma).
///
/// - Palestra: la sera prima a [oraSera] e il giorno stesso a [oraMattina].
/// - Casa: solo il giorno stesso a [oraMattina].
/// - Solo sedute 'da_fare' con un'ora; i promemoria già passati non si
///   programmano (una seduta spostata dopo le 21 della sera prima riceve solo
///   quello del mattino).
/// - Se [oraMattina] non è prima dell'inizio, il promemoria del mattino va
///   un'ora prima della seduta.
library;

/// Una seduta come la vede il calcolo dei promemoria.
typedef SedutaPromemoria = ({
  int id,
  String data, // yyyy-MM-dd
  String ora, // HH:mm ('' = non pianificata)
  String tipo, // palestra | casa1 | casa2
  String scheda, // A | B | C | D
  String stato, // da_fare | fatta | saltata | bloccata
});

class Promemoria {
  const Promemoria({required this.id, required this.quando, required this.titolo, required this.testo});

  final int id;
  final DateTime quando;
  final String titolo;
  final String testo;

  Map<String, dynamic> toJson() =>
      {'id': id, 'quando': quando.millisecondsSinceEpoch, 'titolo': titolo, 'testo': testo};

  @override
  String toString() => '$id $quando · $titolo · $testo';
}

/// Minuti dalla mezzanotte di "HH:mm", [def] se non valido.
int minutiDi(String hhmm, int def) {
  final p = hhmm.trim().split(':');
  if (p.length != 2) return def;
  final h = int.tryParse(p[0]), m = int.tryParse(p[1]);
  if (h == null || m == null || h < 0 || h > 23 || m < 0 || m > 59) return def;
  return h * 60 + m;
}

/// Id della notifica: due per seduta (sera, mattino).
int idPromemoria(int idSeduta, {required bool sera}) => 3000 + (idSeduta % 1000) * 2 + (sera ? 0 : 1);

List<Promemoria> calcolaPromemoria(
  Iterable<SedutaPromemoria> sedute, {
  required DateTime adesso,
  String oraSera = '21:00',
  String oraMattina = '07:30',
}) {
  final sera = minutiDi(oraSera, 21 * 60);
  final mattina = minutiDi(oraMattina, 7 * 60 + 30);
  final out = <Promemoria>[];
  for (final s in sedute) {
    if (s.stato != 'da_fare' || s.ora.isEmpty) continue;
    final g = DateTime.tryParse(s.data);
    final ini = minutiDi(s.ora, -1);
    if (g == null || ini < 0) continue;
    final inizio = DateTime(g.year, g.month, g.day, ini ~/ 60, ini % 60);
    if (!inizio.isAfter(adesso)) continue;

    var quandoMattina = DateTime(g.year, g.month, g.day, mattina ~/ 60, mattina % 60);
    if (!quandoMattina.isBefore(inizio)) quandoMattina = inizio.subtract(const Duration(hours: 1));

    if (s.tipo == 'palestra') {
      final quandoSera = DateTime(g.year, g.month, g.day - 1, sera ~/ 60, sera % 60);
      if (quandoSera.isAfter(adesso)) {
        out.add(Promemoria(
          id: idPromemoria(s.id, sera: true),
          quando: quandoSera,
          titolo: '🎒 Domani palestra',
          testo: 'Domani palestra, scheda ${s.scheda} · prepara la borsa: scarpe, asciugamano, borraccia',
        ));
      }
      if (quandoMattina.isAfter(adesso)) {
        out.add(Promemoria(
          id: idPromemoria(s.id, sera: false),
          quando: quandoMattina,
          titolo: '🏋️ Oggi palestra · scheda ${s.scheda}',
          testo: 'Oggi palestra alle ${s.ora} · hai la borsa?',
        ));
      }
    } else if (quandoMattina.isAfter(adesso)) {
      final nome = s.tipo == 'casa1' ? 'Casa 1' : 'Casa 2';
      out.add(Promemoria(
        id: idPromemoria(s.id, sera: false),
        quando: quandoMattina,
        titolo: '🏠 Oggi $nome',
        testo: 'Oggi $nome · 20 minuti alle ${s.ora}',
      ));
    }
  }
  out.sort((a, b) => a.quando.compareTo(b.quando));
  return out;
}
