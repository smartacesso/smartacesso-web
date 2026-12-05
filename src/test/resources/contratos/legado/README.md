# Contratos do legado

Cada `.json` descreve uma resposta do legado (`smart-acesso-web`) que este backend precisa reproduzir.
O `ContratoLegadoTest` executa a mesma requisição aqui e compara status e corpo.

- `origem`: classe e método do legado que define a resposta, e o commit lido.
- `corpo`: JSON esperado. Valores variáveis usam marcadores: `{{string}}`, `{{number}}`,
  `{{boolean}}` e `{{qualquer}}`. Campo com valor `null` pode faltar na resposta.
- `corpoTexto`: resposta em texto puro.

Estes arquivos foram escritos a partir do código do legado (main `875ad01`). Quando houver um
ambiente de homologação do legado, troque por respostas gravadas de verdade, por exemplo:

```powershell
curl.exe -s -X POST https://<host>/sistema/restful-services/app/login -H "Content-Type: application/json" -d '{"cliente":"x","login":"y","senha":"errada"}'
```

Todo endpoint portado do legado ganha um arquivo aqui antes de ir para produção.
