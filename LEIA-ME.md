# Controle Bluetooth – Ferrari SF-25 (Shell Racing Legends 1/41)

Protocolo (BLE, sem criptografia): serviço `FFF0`, característica `FFF1`, escrita sem resposta,
8 bytes a cada 50 ms: `[modo(1|2), frente, ré, esquerda, direita, luz, turbo, giro]` (cada um 0/1).
Parado = `01 00 00 00 00 00 00 00`. Nome do carrinho começa com `SL-` (ex.: `SL-SF-25`).

## Opção A – sem Mac (mais fácil)
1. Instale o app gratuito **Bluefy** na App Store (o Safari não tem Bluetooth).
2. Hospede `web/index.html` (ex.: GitHub Pages) e abra o link no Bluefy.
3. Ligue o carrinho, toque em **Conectar** e escolha `SL-SF-25`.

## Opção B – app nativo (precisa de Mac + Xcode)
1. Xcode → New Project → iOS App, nome `FerrariRC`, interface SwiftUI.
2. Substitua o código pelo arquivo `ios/FerrariRC/FerrariRCApp.swift` (apague ContentView.swift).
3. Em Target → Info, adicione `Privacy - Bluetooth Always Usage Description` = "Controlar o carrinho".
4. Conecte o iPhone, escolha seu Apple ID em Signing e clique em ▶ Run.
   No iPhone: Ajustes → Geral → VPN e Gerenciamento → confiar no desenvolvedor.

Dica: feche o app oficial da Shell antes — o carrinho aceita só uma conexão.
