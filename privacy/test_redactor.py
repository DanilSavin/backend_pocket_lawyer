import unittest

from redactor import redact
from server import entities


class RedactorTest(unittest.TestCase):
    def test_party_label_is_not_a_name(self):
        text = 'Заказчик возмещает расходы Исполнителя. Иван Петров'
        def marked(value):
            for token in ('Заказчик', 'Исполнителя', 'Иван Петров'):
                start = value.index(token)
                yield start, start + len(token), 'PER'
        self.assertEqual(redact(text, marked)['text'], 'Заказчик возмещает расходы Исполнителя. [ФИО_1]')

    def test_explicit_labels_take_precedence(self):
        result = redact('ИНН 1234567890, СНИЛС 81234567890, тел. 8(800)123-45-67', lambda _: [])
        self.assertEqual(result['counts'], {'ИНН': 1, 'СНИЛС': 1, 'ТЕЛЕФОН': 1})

    def test_contract(self):
        result = redact("""Договор найма от 17.03.2026
Иванов Иван Иванович, паспорт 45 12 123456, выдан ОВД Центрального района
Адрес регистрации г. Тверь, ул. Садовая, д. 5, кв. 8
Контакты +7 (999) 123-45-67; e-mail test@example.org
СНИЛС 112-233-445 95, ИНН 123456789012
Р/с 40817810099910004312 БИК 044525225
Дата рождения 01.09.1988
Сумма 45 000 рублей в месяц, срок 30 рабочих дней.
Иванов Иван Иванович обязуется оплатить услуги.""", entities)
        text = result['text']
        for secret in ['Иван', '123456', 'ОВД', 'Садовая', 'кв. 8', 'Тверь', '999', 'example',
                       '112-233', '4081781', '044525225', '1988']:
            self.assertNotIn(secret, text)
        for term in ('17.03.2026', '45 000 рублей', '30 рабочих дней'):
            self.assertIn(term, text)
        self.assertEqual(text.count('[ФИО_1]'), 2)

    def test_without_ner(self):
        text = redact('ПЕТРОВ ПЁТР ПЕТРОВИЧ и И. И. Иванов. Карта 1234 5678 9012 3456.\n'
                      'Стоимость 1000000000 руб. Аванс выдан в день заключения договора.', lambda _: [])['text']
        for secret in ['ПЕТРОВ', 'Иванов', '5678']:
            self.assertNotIn(secret, text)
        self.assertIn('1000000000 руб.', text)
        self.assertIn('в день заключения договора', text)

    def test_overlapping_matches_and_normalization(self):
        result = redact('Иванов\u200b Иван Иванович\r\nДоговор', lambda _: [(0, 6, 'PER')])
        self.assertEqual(result, {'text': '[ФИО_1]\nДоговор', 'counts': {'ФИО': 1}})


if __name__ == '__main__':
    unittest.main()
