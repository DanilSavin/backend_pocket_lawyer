import json
from natasha import Doc, NewsEmbedding, NewsNERTagger, Segmenter
from redactor import redact

segmenter = Segmenter()
tagger = NewsNERTagger(NewsEmbedding())


def entities(text):
    # Overlap windows to keep names split at a boundary in scope. All offsets are local.
    for offset in range(0, len(text), 3000):
        start = max(0, offset - 160)
        doc = Doc(text[start:offset + 3160])
        doc.segment(segmenter)
        if not doc.tokens:
            continue
        doc.tag_ner(tagger)
        for span in doc.spans:
            if span.stop + start > offset and span.start + start < offset + 3000:
                yield start + span.start, start + span.stop, span.type


def application(env, respond):
    headers = [('Content-Type', 'application/json'), ('Cache-Control', 'no-store')]
    if (env['REQUEST_METHOD'], env['PATH_INFO']) == ('GET', '/health'):
        respond('200 OK', headers)
        return [b'{}']
    try:
        if (env['REQUEST_METHOD'], env['PATH_INFO']) != ('POST', '/redact'):
            raise ValueError()
        size = int(env['CONTENT_LENGTH'])
        if not 0 < size <= 4_000_000:
            raise ValueError()
        text = env['wsgi.input'].read(size).decode('utf-8')
        result = json.dumps(redact(text, entities), ensure_ascii=False).encode()
    except Exception:
        respond('422 Unprocessable Entity', headers)
        return [b'{}']
    respond('200 OK', headers)
    return [result]
