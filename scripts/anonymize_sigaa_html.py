#!/usr/bin/env python3
"""
Anonimizador local de HTML do SIGAA (si3.ufc.br) para criação segura de fixtures de teste.

- 100% offline (apenas biblioteca padrão do Python 3).
- Remove/mascara: nome, matrícula/SIAPE, CPF, RG, e-mail, telefone, tokens de sessão
  (JSESSIONID, javax.faces.ViewState, CSRF/tickets/chaves em URL e inputs hidden),
  IDs pessoais em URLs e avatares/fotos.
- Nunca imprime os valores sensíveis originais no relatório.

Uso:
  python3 scripts/anonymize_sigaa_html.py portal.html -o android/app/src/test/resources/fixtures/sigaa/portal_discente.html
  python3 scripts/anonymize_sigaa_html.py participantes.html --name "Meu Nome" --extra-term "meuusuario" -o saida.html
  python3 scripts/anonymize_sigaa_html.py --in-dir ./brutos --out-dir ./anonimizados
"""

from __future__ import annotations

import argparse
import re
import sys
import unicodedata
from collections import Counter
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Tuple


CPF_FORMATTED_RE = re.compile(r"\b\d{3}\.\d{3}\.\d{3}-\d{2}\b")
CPF_LABELED_RE = re.compile(r"(?i)(cpf\s*(?:n[º°o]\.?)?\s*[:\-]?\s*(?:<[^>]+>\s*)*)(\d{11})\b")
RG_LABELED_RE = re.compile(
    r"(?i)(\brg\s*(?:n[º°o]\.?)?\s*[:\-]?\s*(?:<[^>]+>\s*)*)([0-9][0-9.\-]{4,14}[0-9Xx])"
)
EMAIL_RE = re.compile(r"\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b")
MAILTO_RE = re.compile(r"(?i)(href\s*=\s*[\"'])mailto:[^\"']*([\"'])")
PHONE_BR_RE = re.compile(r"(?:\+55\s*)?(?:\(\d{2}\)|\b\d{2})\s*9?\d{4}[\-\s]\d{4}\b")

JSESSIONID_URL_RE = re.compile(r"(?i)(;jsessionid=)[A-Za-z0-9._\-]+")
JSESSIONID_PLAIN_RE = re.compile(r"(?i)(\bjsessionid\s*[=:]\s*[\"']?)[A-Za-z0-9._\-]+")

# Input hidden javax.faces.ViewState (qualquer ordem de atributos)
VIEWSTATE_TAG_RE = re.compile(
    r"(?is)<input\b[^>]*\bname\s*=\s*[\"']javax\.faces\.ViewState[\"'][^>]*>"
)
VALUE_ATTR_RE = re.compile(r"(?i)(\bvalue\s*=\s*)([\"'])(.*?)\2")

# Outros tokens sensíveis em inputs hidden
SENSITIVE_HIDDEN_INPUT_RE = re.compile(
    r"(?is)<input\b[^>]*\bname\s*=\s*[\"']([^\"']*(?:csrf|token|nonce|ticket|chave|autenticacao|auth|session|j_id_jsp)[^\"']*)[\"'][^>]*>"
)

# Parâmetros sensíveis em query strings (links, actions, jsfcljs)
SENSITIVE_QUERY_PARAM_RE = re.compile(
    r"(?i)((?:&amp;|[?&;'\"]\s*)(?:jsessionid|javax\.faces\.ViewState|csrf|csrf_token|token|ticket|chave|autenticacao|hash|idFoto|idPessoa|idDiscente|idUsuario|idServidor|idDocente|cpf|matricula|siape|login|email)\s*=\s*)([^&'\"<>\s}]+)"
)
# Pares JSF em chamadas jsfcljs(..., {'chave':'valor', ...}) ou CSV jsfcljs(form, 'k,v,key,<hex>', '_blank')
JSF_MAP_SENSITIVE_PAIR_RE = re.compile(
    r"(?i)(['\"](?:javax\.faces\.ViewState|idFoto|idPessoa|idDiscente|idUsuario|idServidor|idDocente|cpf|matricula|siape|token|chave|ticket)['\"]\s*:\s*['\"])([^'\"]+)(['\"])"
)
JSF_CSV_KEY_RE = re.compile(r"(?i)(,\s*key\s*,\s*)([0-9a-f]{16,})")
ID_PESSOA_NUM_RE = re.compile(r"(?i)(['\"]idPessoa['\"]\s*:\s*)(\d+)")
MENSAGEM_SHOW_RE = re.compile(r"(?i)(Mensagem\.show\(\s*\d+\s*,\s*['\"])([^'\"]+)(['\"]\s*\))")
DOCENTE_SITE_URL_RE = re.compile(r"(?i)(https?://(?:www\.)?si3\.ufc\.br/site/)([A-Za-z0-9._\-]+)")

# Fotos de perfil do SIGAA
VER_FOTO_RE = re.compile(r"(?i)(src\s*=\s*[\"'])(?:https?://[^\"']+)?/sigaa/verFoto[^\"']*([\"'])")

# Campos rotulados no HTML clássico do SIGAA (tabela, <strong>Rótulo:</strong> valor ou Rótulo: <em>valor</em>)
LABELED_ID_RE = re.compile(
    r"(?is)((?:matr[ií]cula|siape|c[oó]digo\s+de\s+acesso)\s*:?\s*(?:</(?:th|td|strong|b|span|label)>\s*)?(?:<(?:em|td|span|div|dd|b|strong)[^>]*>\s*)*)\b(\d{5,12})\b"
)
LABELED_USER_RE = re.compile(
    r"(?is)((?:usu[aá]rio|login)\s*:?\s*(?:</(?:th|td|strong|b|span|label)>\s*(?:<(?:td|span|div|dd)[^>]*>\s*)*)?)([A-Za-z][A-Za-z0-9._\-]{2,31})"
)
LABELED_PERSON_RE = re.compile(
    r"(?is)((?:discente|aluno\(a\)?|alun[oa]|docente|professor\(a\)?|orientador\(a\)?|coordenador\(a\)?|nome(?:\s+completo)?)\s*:?\s*</(?:th|td|strong|b|span|label)>\s*(?:<(?:td|span|div|dd|a|p)[^>]*>\s*)*)([^<\n\r]{3,100})"
)

# Cabeçalho de usuário logado (#info-usuario clássico e layout real UFC)
INFO_USUARIO_BLOCK_RE = re.compile(
    r"(?is)(<div\b[^>]*id\s*=\s*[\"']info-usuario[\"'][^>]*>)(.*?)(</div>)"
)
USUARIO_P_SPAN_RE = re.compile(
    r"(?is)(<p\b[^>]*class\s*=\s*[\"'][^\"']*usuario[^\"']*[\"'][^>]*>.*?<span[^>]*>)(.*?)(</span>)"
)
USUARIO_UNIT_RE = re.compile(r"(?is)(<p\b[^>]*class\s*=\s*[\"'][^\"']*unidade[^\"']*[\"'][^>]*>)(.*?)(</p>)")
UFC_NOME_USUARIO_DIV_RE = re.compile(
    r"(?is)(<div\b[^>]*class\s*=\s*[\"'][^\"']*\bnome_usuario\b[^\"']*[\"'][^>]*>\s*<p[^>]*>)(.*?)(</p>)"
)
UFC_INFO_UNIDADE_DIV_RE = re.compile(
    r"(?is)(<div\b[^>]*class\s*=\s*[\"'][^\"']*\binfo_unidade\b[^\"']*[\"'][^>]*>\s*<p[^>]*>)(.*?)(</p>)"
)

# Células e cabeçalhos de participantes (incluindo table.participantes real da UFC)
PARTICIPANT_CELL_NAME_RE = re.compile(
    r"(?is)(<td\b[^>]*class\s*=\s*[\"'][^\"']*(?:nome|participante|discente|docente)[^\"']*[\"'][^>]*>\s*(?:<strong>|<b>)?\s*)([^<\n\r]{3,100})"
)
PARTICIPANT_STRONG_HEADER_RE = re.compile(
    r"(?is)(<tr\b[^>]*class\s*=\s*[\"'][^\"']*(?:linhaPar|linhaImpar|par|impar|participante)[^\"']*[\"'][^>]*>.*?<td\b[^>]*>\s*(?:<img[^>]*>\s*)?(?:<strong>|<b>)\s*)([^<\n\r]{3,100})(\s*</(?:strong|b)>)"
)
PARTICIPANTES_TABLE_RE = re.compile(
    r"(?is)(<table\b[^>]*class\s*=\s*[\"'][^\"']*\bparticipantes\b[^\"']*[\"'][^>]*>)(.*?)(</table>)"
)
STRONG_LINK_NAME_RE = re.compile(
    r"(?is)(<strong>\s*<a\b[^>]*>)(.*?)(</a>\s*</strong>)"
)
STRONG_TEXT_BEFORE_LINK_RE = re.compile(
    r"(?is)(<strong>\s*)([^<]{3,100}?)(\s*<a\b)"
)
# Tabela de notas (table.tabelaRelatorio) — 1ª td = matrícula, 2ª td = nome
TABELA_RELATORIO_RE = re.compile(
    r"(?is)(<table\b[^>]*class\s*=\s*[\"'][^\"']*\btabelaRelatorio\b[^\"']*[\"'][^>]*>.*?<tbody>)(.*?)(</tbody>)"
)
TR_FIRST_TWO_TDS_RE = re.compile(
    r"(?is)(<tr\b[^>]*>\s*<td\b[^>]*>\s*)([^<]+?)(\s*</td>\s*<td\b[^>]*>\s*)([^<]+?)(\s*</td>)"
)

# Bloco de senha (caso alguém salve a tela com autofill value)
PASSWORD_INPUT_VALUE_RE = re.compile(
    r"(?is)<input\b[^>]*\btype\s*=\s*[\"']password[\"'][^>]*>"
)

# Tokens JWT / Bearer soltos
BEARER_RE = re.compile(r"(?i)(bearer\s+)[A-Za-z0-9._\-]{12,}")


def _strip_accents(text: str) -> str:
    nfd = unicodedata.normalize("NFD", text)
    return "".join(ch for ch in nfd if unicodedata.category(ch) != "Mn")


def _build_accent_insensitive_pattern(term: str) -> re.Pattern[str]:
    char_map = {
        "a": "[aàáâãä]",
        "e": "[eèéêë]",
        "i": "[iìíîï]",
        "o": "[oòóôõö]",
        "u": "[uùúûü]",
        "c": "[cç]",
        "n": "[nñ]",
    }
    pieces: List[str] = []
    for ch in _strip_accents(term.strip()).lower():
        if ch.isspace():
            pieces.append(r"\s+")
        elif ch in char_map:
            pieces.append(char_map[ch])
        else:
            pieces.append(re.escape(ch))
    return re.compile("(?i)" + "".join(pieces))


def _looks_like_placeholder(value: str) -> bool:
    upper = value.strip().upper()
    return (
        not upper
        or "ANON" in upper
        or "EXEMPLO" in upper
        or upper in {"MATRICULA", "USUARIO", "DOCENTE", "DISCENTE", "NOME", "EMAIL"}
        or upper.startswith("DOCENTE EXEMPLO")
        or upper.startswith("ALUNO EXEMPLO")
        or upper.startswith("ANON_")
    )


def _should_skip_labeled_person(label_html: str, value: str) -> bool:
    stripped = value.strip()
    if _looks_like_placeholder(stripped):
        return True
    # Evita mascarar números puros ou rótulos curtos demais/genéricos
    if re.fullmatch(r"[\d\s.\-/():]+", stripped):
        return True
    if stripped.lower() in {"não informado", "nao informado", "sem informações", "todos", "nenhum", "ativo"}:
        return True
    return False


class SigaaHtmlAnonymizer:
    """Anonimizador determinístico com contadores por categoria."""

    def __init__(self, explicit_names: Iterable[str] = (), extra_terms: Iterable[str] = ()) -> None:
        self.explicit_names = [n.strip() for n in explicit_names if n and n.strip()]
        self.extra_terms = [t.strip() for t in extra_terms if t and t.strip()]

    def anonymize(self, html: str) -> Tuple[str, Dict[str, int]]:
        stats: Counter[str] = Counter()
        person_map: Dict[str, str] = {}
        email_map: Dict[str, str] = {}
        reg_map: Dict[str, str] = {}
        user_map: Dict[str, str] = {}
        name_seq = 0
        teacher_seq = 0
        email_seq = 0
        reg_seq = 0
        user_seq = 0

        def next_person(raw: str, is_teacher: bool = False) -> str:
            nonlocal name_seq, teacher_seq
            key = _strip_accents(raw.strip()).lower()
            if key in person_map:
                return person_map[key]
            if is_teacher:
                teacher_seq += 1
                replacement = f"DOCENTE EXEMPLO {teacher_seq:02d}"
            else:
                name_seq += 1
                replacement = f"ALUNO EXEMPLO {name_seq:02d}"
            person_map[key] = replacement
            return replacement

        def next_email(raw: str) -> str:
            nonlocal email_seq
            key = raw.strip().lower()
            if key.endswith("@anon.ufc.example"):
                return raw
            if key in email_map:
                return email_map[key]
            email_seq += 1
            replacement = f"usuario{email_seq:02d}@anon.ufc.example"
            email_map[key] = replacement
            return replacement

        def next_registration(raw: str) -> str:
            nonlocal reg_seq
            key = raw.strip()
            if key in reg_map:
                return reg_map[key]
            reg_seq += 1
            replacement = f"0000{reg_seq:02d}"
            reg_map[key] = replacement
            return replacement

        def next_username(raw: str) -> str:
            nonlocal user_seq
            key = raw.strip().lower()
            if key in user_map:
                return user_map[key]
            user_seq += 1
            replacement = f"usuario.anon{user_seq:02d}"
            user_map[key] = replacement
            return replacement

        result = html

        # 1. Nomes explícitos fornecidos pelo usuário (antes de heurísticas, para pegar ocorrências soltas)
        for idx, name in enumerate(self.explicit_names, start=1):
            pattern = _build_accent_insensitive_pattern(name)
            placeholder = next_person(name, is_teacher=False)
            result, count = pattern.subn(placeholder, result)
            if count:
                stats["explicit_name"] += count

        # 2. Termos extras (apelido, usuário específico, número de matrícula conhecido, etc.)
        for idx, term in enumerate(self.extra_terms, start=1):
            pattern = _build_accent_insensitive_pattern(term)
            result, count = pattern.subn(f"ANON_TERM_{idx:02d}", result)
            if count:
                stats["extra_term"] += count

        # 3. Senhas preenchidas em <input type="password" value="...">
        def replace_password_value(match: re.Match[str]) -> str:
            tag = match.group(0)
            new_tag, c = VALUE_ATTR_RE.subn(r'\1\2\2', tag)
            if c:
                stats["password_value"] += c
            return new_tag

        result = PASSWORD_INPUT_VALUE_RE.sub(replace_password_value, result)

        # 4. javax.faces.ViewState
        def replace_viewstate(match: re.Match[str]) -> str:
            tag = match.group(0)
            if VALUE_ATTR_RE.search(tag):
                new_tag, c = VALUE_ATTR_RE.subn(r'\1\2ANON_VIEWSTATE_TOKEN\2', tag)
                stats["viewstate"] += c
                return new_tag
            return tag

        result = VIEWSTATE_TAG_RE.sub(replace_viewstate, result)

        # 5. Outros inputs hidden com tokens/chaves
        def replace_sensitive_hidden(match: re.Match[str]) -> str:
            tag = match.group(0)
            if re.search(r"(?i)type\s*=\s*[\"']hidden[\"']", tag) and VALUE_ATTR_RE.search(tag):
                new_tag, c = VALUE_ATTR_RE.subn(r'\1\2ANON_TOKEN\2', tag)
                stats["hidden_token"] += c
                return new_tag
            return tag

        result = SENSITIVE_HIDDEN_INPUT_RE.sub(replace_sensitive_hidden, result)

        # 6. JSESSIONID e Bearer
        result, c = JSESSIONID_URL_RE.subn(r"\1ANON_SESSION_ID", result)
        stats["session_token"] += c
        result, c = JSESSIONID_PLAIN_RE.subn(r"\1ANON_SESSION_ID", result)
        stats["session_token"] += c
        result, c = BEARER_RE.subn(r"\1ANON_BEARER_TOKEN", result)
        stats["session_token"] += c

        # 7. Parâmetros sensíveis em URLs e mapas jsfcljs
        def replace_query_param(match: re.Match[str]) -> str:
            prefix, value = match.group(1), match.group(2)
            if value.startswith("ANON_"):
                return match.group(0)
            stats["sensitive_param"] += 1
            return f"{prefix}ANON_ID"

        result = SENSITIVE_QUERY_PARAM_RE.sub(replace_query_param, result)

        def replace_jsf_pair(match: re.Match[str]) -> str:
            prefix, value, suffix = match.group(1), match.group(2), match.group(3)
            if value.startswith("ANON_"):
                return match.group(0)
            stats["sensitive_param"] += 1
            return f"{prefix}ANON_ID{suffix}"

        result = JSF_MAP_SENSITIVE_PAIR_RE.sub(replace_jsf_pair, result)

        # 7b. Padrões reais UFC: jsfcljs CSV (,key,<hex>), idPessoa numérico, Mensagem.show e /site/<docente>
        result, c = JSF_CSV_KEY_RE.subn(r"\1ANON_KEY", result)
        stats["sensitive_param"] += c

        def replace_id_pessoa_num(match: re.Match[str]) -> str:
            if match.group(2) == "0":
                return match.group(0)
            stats["sensitive_param"] += 1
            return f"{match.group(1)}0"

        result = ID_PESSOA_NUM_RE.sub(replace_id_pessoa_num, result)

        def replace_mensagem_show(match: re.Match[str]) -> str:
            raw_user = match.group(2)
            if raw_user.startswith("usuario.anon"):
                return match.group(0)
            stats["username"] += 1
            return f"{match.group(1)}usuario.anon{match.group(3)}"

        result = MENSAGEM_SHOW_RE.sub(replace_mensagem_show, result)

        def replace_docente_site(match: re.Match[str]) -> str:
            if match.group(2).lower() == "docente.anon":
                return match.group(0)
            stats["username"] += 1
            return f"{match.group(1)}docente.anon"

        result = DOCENTE_SITE_URL_RE.sub(replace_docente_site, result)

        # 8. Fotos de perfil (/sigaa/verFoto?...)
        result, c = VER_FOTO_RE.subn(r"\1/sigaa/img/no_picture.png\2", result)
        stats["photo_url"] += c

        # 9. CPF e RG
        result, c = CPF_FORMATTED_RE.subn("000.000.000-00", result)
        stats["cpf"] += c
        result, c = CPF_LABELED_RE.subn(r"\g<1>00000000000", result)
        stats["cpf"] += c
        result, c = RG_LABELED_RE.subn(r"\g<1>0000000", result)
        stats["rg"] += c

        # 10. E-mails e mailto
        result, c = MAILTO_RE.subn(r"\1mailto:usuario@anon.ufc.example\2", result)
        if c:
            stats["mailto"] += c

        def replace_email(match: re.Match[str]) -> str:
            raw = match.group(0)
            replaced = next_email(raw)
            if replaced != raw:
                stats["email"] += 1
            return replaced

        result = EMAIL_RE.sub(replace_email, result)

        # 11. Telefones brasileiros
        result, c = PHONE_BR_RE.subn("(00) 00000-0000", result)
        stats["phone"] += c

        # 12. Cabeçalho #info-usuario
        def replace_info_usuario(block_match: re.Match[str]) -> str:
            opening, inner, closing = block_match.group(1), block_match.group(2), block_match.group(3)

            def replace_name_span(m: re.Match[str]) -> str:
                raw_name = m.group(2).strip()
                if _looks_like_placeholder(raw_name):
                    return m.group(0)
                stats["person_name"] += 1
                return f"{m.group(1)}{next_person(raw_name, is_teacher=False)}{m.group(3)}"

            inner = USUARIO_P_SPAN_RE.sub(replace_name_span, inner)
            inner, c_unit = USUARIO_UNIT_RE.subn(r"\1UNIDADE EXEMPLO - CAMPUS EXEMPLO\3", inner)
            if c_unit:
                stats["unit_header"] += c_unit
            return f"{opening}{inner}{closing}"

        result = INFO_USUARIO_BLOCK_RE.sub(replace_info_usuario, result)

        # 12b. Cabeçalho #info-usuario no layout real UFC (.nome_usuario p e .info_unidade p)
        def replace_ufc_nome_usuario(m: re.Match[str]) -> str:
            raw_name = m.group(2).strip()
            if _looks_like_placeholder(raw_name):
                return m.group(0)
            stats["person_name"] += 1
            return f"{m.group(1)}{next_person(raw_name, is_teacher=False)}{m.group(3)}"

        result = UFC_NOME_USUARIO_DIV_RE.sub(replace_ufc_nome_usuario, result)
        result, c_ufc_unit = UFC_INFO_UNIDADE_DIV_RE.subn(r"\1UNIDADE EXEMPLO - CAMPUS EXEMPLO\3", result)
        if c_ufc_unit:
            stats["unit_header"] += c_ufc_unit

        # 13. Matrícula / SIAPE rotulados
        def replace_reg(match: re.Match[str]) -> str:
            prefix, number = match.group(1), match.group(2)
            if re.fullmatch(r"0+\d{2}", number):
                return match.group(0)
            stats["registration"] += 1
            return f"{prefix}{next_registration(number)}"

        result = LABELED_ID_RE.sub(replace_reg, result)

        # 14. Usuário / Login rotulado
        def replace_user(match: re.Match[str]) -> str:
            prefix, username = match.group(1), match.group(2)
            if _looks_like_placeholder(username) or username.lower() in {"senha", "login", "invalido"}:
                return match.group(0)
            stats["username"] += 1
            return f"{prefix}{next_username(username)}"

        result = LABELED_USER_RE.sub(replace_user, result)

        # 15. Nomes rotulados (Discente, Docente, Aluno, Professor, Nome)
        def replace_labeled_person(match: re.Match[str]) -> str:
            prefix, value = match.group(1), match.group(2)
            if _should_skip_labeled_person(prefix, value):
                return match.group(0)
            is_teacher = bool(re.search(r"(?i)docente|professor|orientador|coordenador", prefix))
            stats["person_name"] += 1
            trailing_ws = value[len(value.rstrip()) :]
            leading_ws = value[: len(value) - len(value.lstrip())]
            return f"{prefix}{leading_ws}{next_person(value, is_teacher=is_teacher)}{trailing_ws}"

        result = LABELED_PERSON_RE.sub(replace_labeled_person, result)

        # 16. Células e cabeçalhos de participantes
        def replace_participant_cell(match: re.Match[str]) -> str:
            prefix, value = match.group(1), match.group(2)
            if _should_skip_labeled_person(prefix, value):
                return match.group(0)
            is_teacher = bool(re.search(r"(?i)docente", prefix))
            stats["person_name"] += 1
            return f"{prefix}{next_person(value, is_teacher=is_teacher)}"

        result = PARTICIPANT_CELL_NAME_RE.sub(replace_participant_cell, result)

        def replace_participant_strong(match: re.Match[str]) -> str:
            prefix, value, suffix = match.group(1), match.group(2), match.group(3)
            if _should_skip_labeled_person(prefix, value):
                return match.group(0)
            stats["person_name"] += 1
            return f"{prefix}{next_person(value, is_teacher=False)}{suffix}"

        result = PARTICIPANT_STRONG_HEADER_RE.sub(replace_participant_strong, result)

        # 16b. table.participantes real da UFC (docentes em <strong><a>NOME</a></strong> e alunos em <strong>NOME <a...)
        def replace_participantes_table(t_match: re.Match[str]) -> str:
            opening, body, closing = t_match.group(1), t_match.group(2), t_match.group(3)

            def replace_teacher_link(m: re.Match[str]) -> str:
                raw_name = m.group(2).strip()
                if _looks_like_placeholder(raw_name):
                    return m.group(0)
                stats["person_name"] += 1
                return f"{m.group(1)}{next_person(raw_name, is_teacher=True)}{m.group(3)}"

            def replace_student_before_link(m: re.Match[str]) -> str:
                raw_name = m.group(2).strip()
                if _looks_like_placeholder(raw_name):
                    return m.group(0)
                stats["person_name"] += 1
                return f"{m.group(1)}{next_person(raw_name, is_teacher=False)}{m.group(3)}"

            body = STRONG_LINK_NAME_RE.sub(replace_teacher_link, body)
            body = STRONG_TEXT_BEFORE_LINK_RE.sub(replace_student_before_link, body)
            return f"{opening}{body}{closing}"

        result = PARTICIPANTES_TABLE_RE.sub(replace_participantes_table, result)

        # 17. table.tabelaRelatorio (Ver Notas): 1ª td numérica = matrícula, 2ª td = nome do aluno
        def replace_tabela_relatorio(t_match: re.Match[str]) -> str:
            opening, tbody, closing = t_match.group(1), t_match.group(2), t_match.group(3)

            def replace_row(r_match: re.Match[str]) -> str:
                p1, col1, p2, col2, p3 = r_match.groups()
                new_col1 = col1
                new_col2 = col2
                c1_strip = col1.strip()
                c2_strip = col2.strip()
                if re.fullmatch(r"\d{5,12}", c1_strip) and not re.fullmatch(r"0+\d{2}", c1_strip):
                    new_col1 = next_registration(c1_strip)
                    stats["registration"] += 1
                if c2_strip and not _looks_like_placeholder(c2_strip) and not re.fullmatch(r"[\d.,\s\-]+", c2_strip):
                    new_col2 = next_person(c2_strip, is_teacher=False)
                    stats["person_name"] += 1
                return f"{p1}{new_col1}{p2}{new_col2}{p3}"

            return f"{opening}{TR_FIRST_TWO_TDS_RE.sub(replace_row, tbody)}{closing}"

        result = TABELA_RELATORIO_RE.sub(replace_tabela_relatorio, result)

        # Remove zeros do dicionário
        return result, {k: v for k, v in sorted(stats.items()) if v > 0}


def _read_html_with_fallback(path: Path) -> Tuple[str, str]:
    raw = path.read_bytes()
    for encoding in ("utf-8", "iso-8859-1", "cp1252"):
        try:
            return raw.decode(encoding), encoding
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", errors="replace"), "utf-8"


def _format_stats(stats: Dict[str, int]) -> str:
    if not stats:
        return "nenhuma ocorrência sensível encontrada"
    return ", ".join(f"{k}={v}" for k, v in stats.items())


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Anonimiza HTML do SIGAA (UFC) removendo dados pessoais e tokens de sessão."
    )
    parser.add_argument("input", nargs="?", help="Arquivo HTML de entrada (modo arquivo único).")
    parser.add_argument("-o", "--output", help="Arquivo HTML de saída (modo arquivo único).")
    parser.add_argument("--in-dir", help="Diretório de entrada com arquivos .html/.htm/.jsf.")
    parser.add_argument("--out-dir", help="Diretório de saída para os arquivos anonimizados.")
    parser.add_argument(
        "--name",
        action="append",
        default=[],
        help="Nome completo para mascarar em todo o HTML (pode repetir a flag).",
    )
    parser.add_argument(
        "--extra-term",
        action="append",
        default=[],
        help="Termo adicional sensível para mascarar (usuário, matrícula, apelido etc.).",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Apenas mostra contagem de mascaramentos sem gravar arquivos.",
    )
    args = parser.parse_args(argv)

    anonymizer = SigaaHtmlAnonymizer(explicit_names=args.name, extra_terms=args.extra_term)

    if args.in_dir:
        in_dir = Path(args.in_dir)
        out_dir = Path(args.out_dir) if args.out_dir else in_dir / "anonimizados"
        if not in_dir.is_dir():
            print(f"Erro: diretório não encontrado: {in_dir}", file=sys.stderr)
            return 2

        files = sorted(
            p for p in in_dir.iterdir() if p.is_file() and p.suffix.lower() in {".html", ".htm", ".jsf", ".xhtml"}
        )
        if not files:
            print(f"Nenhum arquivo HTML encontrado em {in_dir}", file=sys.stderr)
            return 1

        if not args.dry_run:
            out_dir.mkdir(parents=True, exist_ok=True)

        for src in files:
            content, _ = _read_html_with_fallback(src)
            sanitized, stats = anonymizer.anonymize(content)
            dst = out_dir / src.name
            if not args.dry_run:
                dst.write_text(sanitized, encoding="utf-8")
            prefix = "[dry-run] " if args.dry_run else ""
            print(f"{prefix}{src.name} -> {dst.name}: {_format_stats(stats)}")
        return 0

    if not args.input:
        parser.error("Informe um arquivo de entrada ou use --in-dir.")

    src = Path(args.input)
    if not src.is_file():
        print(f"Erro: arquivo não encontrado: {src}", file=sys.stderr)
        return 2

    dst = Path(args.output) if args.output else src.with_name(f"{src.stem}.anon{src.suffix}")
    content, _ = _read_html_with_fallback(src)
    sanitized, stats = anonymizer.anonymize(content)

    if not args.dry_run:
        dst.parent.mkdir(parents=True, exist_ok=True)
        dst.write_text(sanitized, encoding="utf-8")

    prefix = "[dry-run] " if args.dry_run else ""
    print(f"{prefix}{src.name} -> {dst}: {_format_stats(stats)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
