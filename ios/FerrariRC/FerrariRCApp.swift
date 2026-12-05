import SwiftUI
import CoreBluetooth

@main struct FerrariRCApp: App {
    var body: some Scene { WindowGroup { ContentView() } }
}

final class Car: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    static let svc = CBUUID(string: "FFF0"), chr = CBUUID(string: "FFF1")
    static let batSvc = CBUUID(string: "180F"), batChr = CBUUID(string: "2A19")
    @Published var status = "Procurando carrinho…"
    @Published var battery: Int?
    var fwd = false, back = false, left = false, right = false, turbo = false, donut = false
    @Published var light = false, mode2 = false
    private var cm: CBCentralManager!
    private var p: CBPeripheral?
    private var c: CBCharacteristic?
    private var timer: Timer?

    override init() {
        super.init()
        cm = CBCentralManager(delegate: self, queue: .main)
        timer = Timer.scheduledTimer(withTimeInterval: 0.05, repeats: true) { [weak self] _ in self?.send() }
    }
    func packet() -> Data {
        Data([mode2 ? 2 : 1, fwd ? 1 : 0, (!fwd && back) ? 1 : 0, left ? 1 : 0,
              (!left && right) ? 1 : 0, light ? 1 : 0, turbo ? 1 : 0, donut ? 1 : 0])
    }
    func send() {
        guard let p, let c else { return }
        p.writeValue(packet(), for: c, type: .withoutResponse)
    }
    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        if central.state == .poweredOn { central.scanForPeripherals(withServices: nil); status = "Procurando carrinho…" }
        else { status = "Ligue o Bluetooth" }
    }
    func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral,
                        advertisementData: [String: Any], rssi RSSI: NSNumber) {
        let name = peripheral.name ?? (advertisementData[CBAdvertisementDataLocalNameKey] as? String) ?? ""
        let uuids = advertisementData[CBAdvertisementDataServiceUUIDsKey] as? [CBUUID] ?? []
        guard name.hasPrefix("SL") || name.hasPrefix("Shell") || uuids.contains(Car.svc) else { return }
        central.stopScan(); p = peripheral; peripheral.delegate = self
        status = "Conectando a \(name)…"; central.connect(peripheral)
    }
    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        status = "✅ \(peripheral.name ?? "Carrinho")"
        peripheral.discoverServices([Car.svc, Car.batSvc])
    }
    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral, error: Error?) {
        c = nil; p = nil; battery = nil; status = "Desconectado — procurando…"
        central.scanForPeripherals(withServices: nil)
    }
    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        peripheral.services?.forEach { peripheral.discoverCharacteristics(nil, for: $0) }
    }
    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        for ch in service.characteristics ?? [] {
            if ch.uuid == Car.chr { c = ch }
            if ch.uuid == Car.batChr { peripheral.setNotifyValue(true, for: ch) }
        }
    }
    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor ch: CBCharacteristic, error: Error?) {
        if ch.uuid == Car.batChr, let v = ch.value?.first { battery = Int(v) }
    }
}

struct HoldButton: View {
    let symbol: String; let set: (Bool) -> Void
    @State private var down = false
    var body: some View {
        Image(systemName: symbol).font(.system(size: 36, weight: .bold)).foregroundColor(.white)
            .frame(width: 96, height: 96)
            .background(Circle().fill(down ? Color.red : Color(white: 0.15)))
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { _ in if !down { down = true; set(true) } }
                .onEnded { _ in down = false; set(false) })
    }
}

struct ContentView: View {
    @StateObject var car = Car()
    var body: some View {
        ZStack {
            Color(red: 0.08, green: 0.02, blue: 0.02).ignoresSafeArea()
            VStack(spacing: 20) {
                HStack {
                    Text("🏎️ SF-25").font(.title2.bold())
                    Spacer()
                    Text(car.status + (car.battery.map { " · 🔋\($0)%" } ?? "")).font(.footnote)
                }.foregroundColor(.white).padding()
                Spacer()
                HStack {
                    HStack(spacing: 14) {
                        HoldButton(symbol: "arrow.left") { car.left = $0 }
                        HoldButton(symbol: "arrow.right") { car.right = $0 }
                    }
                    Spacer()
                    VStack(spacing: 14) {
                        HoldButton(symbol: "arrow.up") { car.fwd = $0 }
                        HoldButton(symbol: "arrow.down") { car.back = $0 }
                    }
                }.padding(.horizontal)
                Spacer()
                HStack(spacing: 10) {
                    Toggle("💡 Luz", isOn: $car.light).toggleStyle(.button)
                    HoldButton(symbol: "flame.fill") { car.turbo = $0 }.scaleEffect(0.6)
                    HoldButton(symbol: "arrow.triangle.2.circlepath") { car.donut = $0 }.scaleEffect(0.6)
                    Toggle("Modo 2", isOn: $car.mode2).toggleStyle(.button)
                }.tint(.yellow).padding(.bottom)
            }
        }
    }
}
