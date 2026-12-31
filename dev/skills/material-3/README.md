# material-3 — локальная копия скилла

| | |
|---|---|
| Источник | https://github.com/hamen/material-3-skill |
| Автор | Ivan Morgillo (hamen) |
| Лицензия | MIT, текст в [`LICENSE`](LICENSE) |
| Коммит | `14385f2bf3804d8779f8b4db2604211f1e70b4c1` (2026-07-16) |
| Взято | `skills/material-3/SKILL.md` + `skills/material-3/references/*.md` |

## Что добавлено локально

| Файл | Зачем |
|---|---|
| [`references/procoins-overlay.md`](references/procoins-overlay.md) | Привязка MD3 к правилам GoPinkMoney: `Theme.kt`, `Type.kt`, `dimens.xml`, `AppScreenScaffold`, MVI, `strings.xml` |
| `SKILL.md` → раздел «This workspace: GoPinkMoney» | Короткий вход в оверлей из самого скилла |
| `dev/skills/android-kotlin/SKILL.md` → таблица «Where to look» | Обратная ссылка: код-скилл знает, где спека MD3 |

Текст upstream-файлов не переписан: правки — только добавленные разделы в конце
`SKILL.md`, чтобы обновление сводилось к повторному копированию из репозитория.

## Как обновить

```powershell
git clone --depth 1 https://github.com/hamen/material-3-skill.git $env:TEMP\m3-skill
Copy-Item $env:TEMP\m3-skill\skills\material-3\SKILL.md .\dev\skills\material-3\SKILL.md -Force
Copy-Item $env:TEMP\m3-skill\skills\material-3\references\*.md .\dev\skills\material-3\references\ -Force
```

После копирования вернуть два локальных дополнения: раздел «This workspace» в конце
`SKILL.md` и `references/procoins-overlay.md` (он не перезаписывается — его нет в upstream).
