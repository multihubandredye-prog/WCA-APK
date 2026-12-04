#!/usr/bin/env python3
"""Inventário reproduzível sem alterar XMLs, HTMLs ou revelar seus conteúdos."""
from collections import Counter
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
PROJECTS = ['W_C_A_API.prj.xml', 'W_C_A_API_RECEIVER.prj.xml']

def code_counts(element):
    return Counter(a.findtext('code', default='?') for a in element.findall('Action'))

def scene_files():
    for folder in sorted((ROOT / 'task-scenes').iterdir()):
        if not folder.is_dir():
            continue
        readme = folder / 'README.md'
        text = readme.read_text(encoding='utf-8') if readme.exists() else ''
        listed = re.findall(r'`([^`/]+\.html)`', text)
        current = next((folder / n for n in listed if (folder / n).is_file()), None)
        if not current:
            htmls = sorted(folder.glob('*.html'))
            current = htmls[0] if len(htmls) == 1 else None
        yield folder, current

def generate():
    lines = ['# Inventário inicial da migração WCA para Android', '',
             'Gerado de forma reproduzível; é um mapa de dependências, não comprovação de equivalência.',
             'Códigos de ações e eventos são IDs do XML do Tasker; não são interpretados automaticamente.', '']
    for name in PROJECTS:
        root = ET.parse(ROOT / 'task-project' / name).getroot()
        lines += [f'## {name}', '',
                  f"Tarefas: {len(root.findall('Task'))}; perfis: {len(root.findall('Profile'))}; cenas: {len(root.findall('Scene'))}.",
                  '', '### Tarefas', '', '| ID | Nome | Ações | Códigos (quantidade) |', '|---|---|---:|---|']
        for task in root.findall('Task'):
            counts = code_counts(task)
            codes = ', '.join(f'{code}: {n}' for code, n in counts.most_common())
            lines.append(f"| {task.findtext('id', '?')} | {task.findtext('nme', '?').replace('|', '/')} | {sum(counts.values())} | {codes} |")
        lines += ['', '### Perfis', '', '| ID | Nome | Tarefa | Gatilhos no XML |', '|---|---|---|---|']
        for profile in root.findall('Profile'):
            triggers = ', '.join(f"{e.tag}{(' ' + e.findtext('code')) if e.findtext('code') else ''}" for e in profile if e.tag in ('Time', 'Day', 'Event', 'State'))
            lines.append(f"| {profile.findtext('id', '?')} | {profile.findtext('nme', '?').replace('|', '/')} | {profile.findtext('mid0', '?')} | {triggers} |")
        lines += ['', '### Cenas', '']
        lines += [f"- {scene.findtext('nme', '?')}" for scene in root.findall('Scene')]
        lines.append('')
    lines += ['## HTMLs atuais identificados pelos READMEs', '',
              'A busca textual indica chamadas explícitas; chamadas dinâmicas e HTML embutido no XML exigem revisão manual.', '',
              '| Cena | Arquivo | Chamadas explícitas `Tasker.*` |', '|---|---|---|']
    for folder, current in scene_files():
        if current is None:
            lines.append(f'| {folder.name} | Não identificado automaticamente | Revisar |')
            continue
        content = current.read_text(encoding='utf-8')
        methods = sorted(set(re.findall(r'\bTasker\.([A-Za-z_$][\w$]*)', content)) | set(re.findall(r"taskerCall\(\s*['\"]([^'\"]+)", content)))
        lines.append(f"| {folder.name} | `{current.name}` | {', '.join(methods) or 'Nenhuma chamada explícita encontrada'} |")
    return '\n'.join(lines) + '\n'

if __name__ == '__main__':
    print(generate(), end='')
