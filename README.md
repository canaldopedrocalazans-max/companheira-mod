# Companheira (mod Fabric, Minecraft 1.21.1)

- Spawn: aba "Ovos de Geração" (Ovo de Companheira) ou `/summon companheira:companion`
- Falar: **segure V**, fale, solte. Ela responde em texto no chat **e em voz**.
- Dias 0–2: pacífica (dia 2 já fica estranha). **A partir do dia 3** (3 dias de Minecraft, dormir conta) ela passa a fazer "hacks": embaralha hotbar, derruba item da mão, cegueira, enjoo, falso erro fatal na tela, grito, lentidão + tempestade.
- Chaves de API: edite `config/companheira.json` (criado na primeira execução).
  - `openaiApiKey`: Whisper (ouvir) + TTS (voz)
  - `anthropicApiKey`: Claude (respostas)

## Compilar
1. Instale JDK 21.
2. `gradle wrapper --gradle-version 8.10` (uma vez) e depois `./gradlew build`
3. O .jar sai em `build/libs/`. Precisa do Fabric Loader + Fabric API 0.102.0+1.21.1.

## Trocar o modelo
Coloque o novo .glb em `tools/model.glb` e rode `python3 tools/convert_glb.py`.
Se ela aparecer virada de lado, ajuste `MODEL_YAW_OFFSET` em `CompanionRenderer.java`.
