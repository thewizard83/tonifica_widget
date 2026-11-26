import 'package:flutter_test/flutter_test.dart';
import 'package:tonifica_widget/promemoria.dart';

SedutaPromemoria s(int id, String data, String tipo, {String ora = '12:30', String scheda = 'B', String stato = 'da_fare'}) =>
    (id: id, data: data, ora: ora, tipo: tipo, scheda: scheda, stato: stato);

void main() {
  // settimana tipo: Casa 1 martedì, palestra giovedì, Casa 2 venerdì
  final settimana = [
    s(1, '2026-12-01', 'casa1', scheda: 'casa1'),
    s(2, '2026-12-03', 'palestra'),
    s(3, '2026-12-04', 'casa2', scheda: 'casa2'),
  ];

  test('palestra: sera prima alle 21:00 e mattino alle 07:30; casa solo al mattino', () {
    final l = calcolaPromemoria(settimana, adesso: DateTime(2026, 11, 30, 10));
    expect(l.map((p) => p.quando), [
      DateTime(2026, 12, 1, 7, 30),
      DateTime(2026, 12, 2, 21, 0),
      DateTime(2026, 12, 3, 7, 30),
      DateTime(2026, 12, 4, 7, 30),
    ]);
    expect(l[0].testo, 'Oggi Casa 1 · 20 minuti alle 12:30');
    expect(l[1].testo, 'Domani palestra, scheda B · prepara la borsa: scarpe, asciugamano, borraccia');
    expect(l[2].testo, 'Oggi palestra alle 12:30 · hai la borsa?');
    expect(l[3].testo, 'Oggi Casa 2 · 20 minuti alle 12:30');
    expect(l.map((p) => p.id).toSet().length, 4);
  });

  test('usa l\'ora reale della seduta', () {
    final l = calcolaPromemoria([s(2, '2026-12-03', 'palestra', ora: '13:15', scheda: 'C')],
        adesso: DateTime(2026, 11, 30));
    expect(l.last.testo, 'Oggi palestra alle 13:15 · hai la borsa?');
    expect(l.first.testo, startsWith('Domani palestra, scheda C'));
  });

  test('spostata dopo le 21 della sera prima: solo il promemoria del mattino', () {
    final l = calcolaPromemoria(settimana, adesso: DateTime(2026, 12, 2, 21, 40));
    expect(l.where((p) => p.testo.contains('palestra')).map((p) => p.quando), [DateTime(2026, 12, 3, 7, 30)]);
  });

  test('alle 21:00 in punto la sera è già passata, prima no', () {
    expect(calcolaPromemoria(settimana, adesso: DateTime(2026, 12, 2, 21)).any((p) => p.testo.startsWith('Domani')), false);
    expect(calcolaPromemoria(settimana, adesso: DateTime(2026, 12, 2, 20, 59)).any((p) => p.testo.startsWith('Domani')), true);
  });

  test('nessun promemoria per sedute fatte, saltate o senza ora', () {
    final l = calcolaPromemoria([
      s(1, '2026-12-01', 'casa1', stato: 'fatta'),
      s(2, '2026-12-03', 'palestra', stato: 'saltata'),
      s(3, '2026-12-04', 'casa2', ora: ''),
      s(4, '2026-12-10', 'palestra', stato: 'bloccata'),
    ], adesso: DateTime(2026, 11, 30));
    expect(l, isEmpty);
  });

  test('seduta già iniziata o passata: niente', () {
    expect(calcolaPromemoria(settimana, adesso: DateTime(2026, 12, 4, 12, 30)), isEmpty);
  });

  test('orari scelti nelle impostazioni', () {
    final l = calcolaPromemoria([s(2, '2026-12-03', 'palestra')],
        adesso: DateTime(2026, 11, 30), oraSera: '20:30', oraMattina: '08:00');
    expect(l.map((p) => p.quando), [DateTime(2026, 12, 2, 20, 30), DateTime(2026, 12, 3, 8)]);
  });

  test('seduta prima delle 07:30: promemoria un\'ora prima', () {
    final l = calcolaPromemoria([s(1, '2026-12-01', 'casa1', ora: '07:00')], adesso: DateTime(2026, 11, 30));
    expect(l.single.quando, DateTime(2026, 12, 1, 6));
  });

  test('palestra di lunedì: la sera prima è la domenica, anche a cavallo del mese', () {
    final l = calcolaPromemoria([s(5, '2027-02-01', 'palestra')], adesso: DateTime(2027, 1, 20));
    expect(l.first.quando, DateTime(2027, 1, 31, 21));
  });

  test('ripianificare due volte dà lo stesso risultato (stessi id)', () {
    final a = calcolaPromemoria(settimana, adesso: DateTime(2026, 11, 30));
    final b = calcolaPromemoria(settimana, adesso: DateTime(2026, 11, 30));
    expect(a.map((p) => p.toJson()), b.map((p) => p.toJson()));
  });

  test('orari non validi: valori predefiniti', () {
    final l = calcolaPromemoria([s(2, '2026-12-03', 'palestra')], adesso: DateTime(2026, 11, 30), oraSera: 'x', oraMattina: '25:00');
    expect(l.map((p) => p.quando), [DateTime(2026, 12, 2, 21), DateTime(2026, 12, 3, 7, 30)]);
  });
}
