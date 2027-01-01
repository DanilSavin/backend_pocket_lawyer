"""Local-only redaction. No document text, matches or name dictionary survive a request."""
import re
import unicodedata
from collections import Counter

WORD = r'[А-ЯЁ][а-яё]{1,35}(?:-[А-ЯЁ][а-яё]{1,30})?'
INITIALS = r'[А-ЯЁ]\.(?:[ \t]*[А-ЯЁ]\.)?'
# Stop at another labelled field, a contract clause, or a line boundary.
FIELD = (r'(?=[;\n|]|$|[,.]?\s+(?:тел(?:ефон)?\.?|паспорт|почта|e-?mail|инн|снилс|кпп|бик|'
         r'р/с|к/с|сч[её]т|дата рождения|подпись|адрес|именуем\w*|обязу\w*|в лице|'
         r'стоимость|цена|сумма|размер платы|срок|оплата|номер договора|зарегистрирован\w*)\b)')
RULES = [
    ('ПОЧТА', r'(?<![\w.+-])[\w.+-]{1,100}@[\w.-]{1,120}\.[a-zа-яё]{2,24}\b'),
    ('ТЕЛЕФОН', r'(?:телефон|моб\.?|тел\.?|факс)\s*[:№]?\s*(?P<value>\+?\d[\d() \t.-]{5,25}\d)'),
    ('СНИЛС', r'(?<!\d)\d{3}-\d{3}-\d{3}[ -]?\d{2}(?!\d)'),
    ('СНИЛС', r'снилс\s*[:№]?\s*(?P<value>(?:\d[ -]?){10}\d)\b'),
    ('ИНН', r'инн(?:\s+физического лица)?\s*[:№]?\s*(?P<value>(?:\d[ -]?){9}(?:\d[ -]?\d[ -]?)?\d)\b'),
    ('РЕКВИЗИТЫ', r'\b(?:огрнип|огрн|кпп|бик|к/с|р/с|расч[её]тный сч[её]т|лицевой сч[её]т|номер карты|карта)'
                  r'\s*[:№]?\s*(?P<value>\d[\d -]{6,34}\d)\b'),
    ('СЧЁТ', r'(?<!\d)(?:\d[ -]?){19}\d(?!\d)'),
    ('КАРТА', r'(?<!\d)(?:\d[ -]?){15}\d(?!\d)'),
    ('ПАСПОРТ', r'\bпаспорт(?:а)?(?:\s+(?:гражданина|рф|серия|серии|№|:)){0,4}\s*[:№]?\s*'
                r'(?P<value>\d{2}\s?\d{2}\s*(?:[,;]?\s*(?:номер|№|N))?\s*\d{6})\b'),
    ('ПАСПОРТ', r'(?<!\d)\d{2} ?\d{2}[ ]+(?:№\s*)?\d{6}(?!\d)'),
    # Prefer the explicit field label to the generic 10/11-digit phone pattern.
    ('ТЕЛЕФОН', r'(?<!\d)(?:\+?[78][ \t.-]?)?\(?\d{3}\)?[ \t.-]?\d{3}[ \t.-]?\d{2}[ \t.-]?\d{2}(?!\d)'),
    ('ДОКУМЕНТ', r'(?:код подразделения|к/п)\s*[:№]?\s*(?P<value>\d{3}-?\d{3})\b'),
    ('ДОКУМЕНТ', r'\b(?:кем выдан|выдан[ао]?(?=\s*:?\s*(?:ОВД|ОМВД|УВД|ГУ|МВД|отдел|УФМС|МФЦ|ФМС|управлен|\d{2}[./]))|место рождения)\s*:?[ \t]+(?P<value>[^\n;|]{3,195}?)' + FIELD),
    ('ДАТА_РОЖДЕНИЯ', r'(?:дат[аы] рождения|родил(?:ся|ась)|д\.?\s*р\.)\s*[:\-]?\s*'
                      r'(?P<value>\d{1,2}[./ -](?:\d{1,2}|[а-яё]{3,10})[./ -]\d{2,4})'),
    ('ДАТА_РОЖДЕНИЯ', r'\b\d{1,2}[./ -](?:\d{1,2}|[а-яё]{3,10})[./ -]\d{4}(?=\s*(?:г\.?\s*р\.|года рождения))'),
    ('АДРЕС', r'(?:\bадрес(?:у|а)?(?:\s+(?:регистрации|проживания|места жительства|доставки|объекта|квартиры))?'
              r'|проживающ\w* по адресу|зарегистрирован[аы]? по адресу|место жительства)'
              r'(?:\s*[:\-]\s*|[ \t]+(?=(?:\d{6}\b|г\.|город\b|пос\.|ул\.|[а-яё-]+,)))'
              r'(?P<value>[^\n;|]{3,245}?)' + FIELD),
    ('АДРЕС', r'(?<!\w)(?:\d{6},\s*)?(?:г\.[ \t]*[а-яё-]+[, ]+[ \t]*)?'
              r'(?:улица|ул\.|переулок|пер\.|проспект|пр-т|шоссе|бульвар|наб\.|площадь|проезд)\s*'
              r'[^\n;|]{1,100}?(?:д(?:ом)?\.?\s*|,\s*)\d+[а-я]?(?:/\d+)?'
              r'(?:[ ,]+(?:корпус|корп\.?|кв(?:артира)?\.?|офис|стр\.?|к\.|пом\.?)\s*[\dа-я/-]+){0,4}'),
    ('ФИО', r'\b(?:ф\.?и\.?о\.?|фамилия|отчество|имя)\s*:\s*(?P<value>[а-яё-]{2,40}(?:[ \t]+[а-яё-]{2,40}){0,2})'),
    ('ФИО', r'(?-i:\b(?:' + WORD + r'[ \t]+' + WORD + r'[ \t]+[А-ЯЁ][а-яё-]{1,35}(?:вич|вна|вны|вичу|вича|вной|вичем|вну)'
            r'|' + WORD + r'[ \t]*' + INITIALS + r'|' + INITIALS + r'[ \t]*' + WORD + r'\b))'),
    ('ФИО', r'\b[а-яё-]{2,36}[ \t]+[а-яё-]{2,36}[ \t]+[а-яё-]{2,36}(?:ович|евич|овна|евна|ична)\b'),
    ('ИДЕНТИФИКАТОР', r'(?<!\d)\d{10,22}(?!\d)'),
]
PATTERNS = [(name, re.compile(pattern, re.I)) for name, pattern in RULES]
SAFE_LOCATIONS = {'рф', 'россия', 'россии', 'российская федерация', 'российской федерации', 'российскую федерацию'}


PARTY_ROLE = re.compile(r'заказчик(?:а|у|ом|е)?|исполнител[ьяюе]|исполнителем', re.I)


def normalize(text):
    text = unicodedata.normalize('NFC', text.replace('\r\n', '\n').replace('\r', '\n'))
    text = re.sub(r'[\u200b-\u200f\u202a-\u202e\u2060-\u2069\ufeff]', '', text).replace('\xa0', ' ')
    return text


def detect(text, entities):
    for priority, (name, pattern) in enumerate(PATTERNS):
        for match in pattern.finditer(text):
            start, end = match.span('value' if 'value' in pattern.groupindex else 0)
            if not pattern.groupindex and name in ('ТЕЛЕФОН', 'ИДЕНТИФИКАТОР', 'ПАСПОРТ') and re.match(
                    r'\s*(?:₽|руб\b|рубл|р\.)', text[end:end + 16], re.I):
                continue
            yield start, end, priority, name
    for start, end, kind in entities(text):
        value = text[start:end]
        # An isolated party label is not a name. Keep every other match, including explicit fields.
        if kind == 'PER' and PARTY_ROLE.fullmatch(value.strip()):
            continue
        if kind in ('PER', 'LOC') and value.lower() not in SAFE_LOCATIONS and re.search(r'[a-zа-яё]', value, re.I):
            yield start, end, len(RULES), 'ФИО' if kind == 'PER' else 'АДРЕС'


def merge_spans(spans):
    # Coalesce intersections rather than leaving the tail of a longer detection visible.
    groups = []
    for start, end, priority, name in sorted(spans):
        if groups and groups[-1][1] > start:
            left, right, prev, label = groups[-1]
            priority, name = min((prev, label), (priority, name))
            groups[-1] = (left, max(right, end), priority, name)
        else:
            groups.append((start, end, priority, name))

    return groups


def mask(text, groups):
    counts, unique, ids, output = Counter(), Counter(), {}, []
    pos = 0
    for start, end, _, name in groups:
        value = text[start:end].strip()
        key = (name, re.sub(r'\s+', ' ', value.casefold()))
        if key not in ids:
            unique[name] += 1
            ids[key] = unique[name]
        counts[name] += 1
        output.extend((text[pos:start], f'[{name}_{ids[key]}]'))
        pos = start + len(text[start:end].rstrip())
    output.append(text[pos:])
    return {'text': ''.join(output), 'counts': dict(counts)}


def redact(text, entities):
    normalized = normalize(text)
    return mask(normalized, merge_spans(detect(normalized, entities)))
