package dev.fourrunner.dash.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Plain-English meanings for fault codes, for the ones a gasoline V6 4Runner is most likely to show. Written for this app
 * from the standard code numbering. A code says what the computer noticed, not which part to buy.
 */
public class Codes {
    private static final String LIST =
        "P0010 Intake cam timing valve circuit, bank 1|P0011 Intake cam timing too advanced, bank 1|P0012 Intake cam timing too late, bank 1|"
        + "P0013 Exhaust cam timing valve circuit, bank 1|P0014 Exhaust cam timing too advanced, bank 1|P0015 Exhaust cam timing too late, bank 1|"
        + "P0016 Crank and cam timing do not match, bank 1 sensor A|P0017 Crank and cam timing do not match, bank 1 sensor B|"
        + "P0018 Crank and cam timing do not match, bank 2 sensor A|P0019 Crank and cam timing do not match, bank 2 sensor B|"
        + "P0020 Intake cam timing valve circuit, bank 2|P0021 Intake cam timing too advanced, bank 2|P0022 Intake cam timing too late, bank 2|"
        + "P0023 Exhaust cam timing valve circuit, bank 2|P0024 Exhaust cam timing too advanced, bank 2|P0025 Exhaust cam timing too late, bank 2|"
        + "P0031 Air-fuel sensor heater low, bank 1 before the catalyst|P0032 Air-fuel sensor heater high, bank 1 before the catalyst|"
        + "P0037 Oxygen sensor heater low, bank 1 after the catalyst|P0038 Oxygen sensor heater high, bank 1 after the catalyst|"
        + "P0051 Air-fuel sensor heater low, bank 2 before the catalyst|P0052 Air-fuel sensor heater high, bank 2 before the catalyst|"
        + "P0057 Oxygen sensor heater low, bank 2 after the catalyst|P0058 Oxygen sensor heater high, bank 2 after the catalyst|"
        + "P0100 Air flow sensor circuit|P0101 Air flow sensor reading out of range|P0102 Air flow sensor reading low|P0103 Air flow sensor reading high|"
        + "P0110 Intake air temperature sensor circuit|P0111 Intake air temperature reading out of range|P0112 Intake air temperature sensor low|P0113 Intake air temperature sensor high|"
        + "P0115 Coolant temperature sensor circuit|P0116 Coolant temperature reading out of range|P0117 Coolant temperature sensor low|P0118 Coolant temperature sensor high|"
        + "P0120 Throttle position sensor circuit|P0121 Throttle position reading out of range|P0122 Throttle position sensor low|P0123 Throttle position sensor high|"
        + "P0125 Coolant too cold for normal fuel control|P0128 Coolant not warming up as expected, often the thermostat|"
        + "P0136 Oxygen sensor circuit, bank 1 after the catalyst|P0137 Oxygen sensor low, bank 1 after the catalyst|P0138 Oxygen sensor high, bank 1 after the catalyst|"
        + "P0141 Oxygen sensor heater, bank 1 after the catalyst|P0156 Oxygen sensor circuit, bank 2 after the catalyst|P0157 Oxygen sensor low, bank 2 after the catalyst|"
        + "P0158 Oxygen sensor high, bank 2 after the catalyst|P0161 Oxygen sensor heater, bank 2 after the catalyst|"
        + "P0171 Too much air or too little fuel, bank 1 (running lean)|P0172 Too much fuel or too little air, bank 1 (running rich)|"
        + "P0174 Too much air or too little fuel, bank 2 (running lean)|P0175 Too much fuel or too little air, bank 2 (running rich)|"
        + "P0220 Second throttle position sensor circuit|P0222 Second throttle position sensor low|P0223 Second throttle position sensor high|P0230 Fuel pump circuit|"
        + "P0300 Misfire on more than one cylinder|P0301 Misfire on cylinder 1|P0302 Misfire on cylinder 2|P0303 Misfire on cylinder 3|"
        + "P0304 Misfire on cylinder 4|P0305 Misfire on cylinder 5|P0306 Misfire on cylinder 6|"
        + "P0325 Knock sensor circuit, bank 1|P0327 Knock sensor low, bank 1|P0328 Knock sensor high, bank 1|P0330 Knock sensor circuit, bank 2|P0332 Knock sensor low, bank 2|P0333 Knock sensor high, bank 2|"
        + "P0335 Crankshaft position sensor circuit|P0339 Crankshaft position sensor cuts in and out|P0340 Camshaft position sensor circuit, bank 1|P0345 Camshaft position sensor circuit, bank 2|"
        + "P0351 Ignition coil 1 circuit|P0352 Ignition coil 2 circuit|P0353 Ignition coil 3 circuit|P0354 Ignition coil 4 circuit|P0355 Ignition coil 5 circuit|P0356 Ignition coil 6 circuit|"
        + "P0401 Exhaust gas recirculation flow too low|P0412 Secondary air valve circuit|P0418 Secondary air pump circuit|P0420 Catalytic converter working below its limit, bank 1|"
        + "P0430 Catalytic converter working below its limit, bank 2|P0440 Fuel vapor system fault|P0441 Fuel vapor purge flow wrong|P0442 Small fuel vapor leak|P0443 Fuel vapor purge valve circuit|"
        + "P0446 Fuel vapor vent fault|P0450 Fuel vapor pressure sensor circuit|P0451 Fuel vapor pressure reading out of range|P0452 Fuel vapor pressure sensor low|P0453 Fuel vapor pressure sensor high|"
        + "P0455 Large fuel vapor leak, sometimes a loose gas cap|P0456 Very small fuel vapor leak, sometimes a loose gas cap|P0500 Vehicle speed sensor|P0504 Brake switches disagree|P0505 Idle speed control|"
        + "P0560 System voltage|P0604 Engine computer memory|P0606 Engine computer processor|P0607 Engine computer performance|P0617 Starter relay circuit stuck on|P0657 Throttle motor supply voltage|"
        + "P0705 Gear selector position sensor|P0710 Transmission fluid temperature sensor circuit|P0711 Transmission fluid temperature reading out of range|P0712 Transmission fluid temperature sensor low|P0713 Transmission fluid temperature sensor high|"
        + "P0717 No signal from the transmission input speed sensor|P0722 No signal from the transmission output speed sensor|P0724 Brake switch stuck on|P0729 Gear 6 ratio wrong|P0731 Gear 1 ratio wrong|P0732 Gear 2 ratio wrong|P0733 Gear 3 ratio wrong|P0734 Gear 4 ratio wrong|P0735 Gear 5 ratio wrong|"
        + "P0741 Torque converter lock-up not working, valve stuck|P0748 Transmission pressure valve A circuit|P0751 Shift valve A stuck|P0756 Shift valve B stuck|P0761 Shift valve C stuck|P0766 Shift valve D stuck|P0776 Transmission pressure valve B stuck|"
        + "P0850 Park or neutral switch circuit|P0973 Shift valve A circuit low|P0974 Shift valve A circuit high|P0976 Shift valve B circuit low|P0977 Shift valve B circuit high|"
        + "P2102 Throttle motor circuit low|P2103 Throttle motor circuit high|P2111 Throttle stuck open|P2112 Throttle stuck closed|P2118 Throttle motor current|P2119 Throttle not moving as commanded|"
        + "P2121 Gas pedal sensor reading out of range|P2122 Gas pedal sensor low|P2123 Gas pedal sensor high|P2127 Second gas pedal sensor low|P2128 Second gas pedal sensor high|P2135 Throttle sensors disagree|P2138 Gas pedal sensors disagree|"
        + "P2195 Air-fuel sensor stuck lean, bank 1|P2196 Air-fuel sensor stuck rich, bank 1|P2197 Air-fuel sensor stuck lean, bank 2|P2198 Air-fuel sensor stuck rich, bank 2|"
        + "P2440 Secondary air valve stuck open, bank 1|P2441 Secondary air valve stuck closed, bank 1|P2442 Secondary air valve stuck open, bank 2|P2443 Secondary air valve stuck closed, bank 2|P2445 Secondary air pump stuck off|P2714 Transmission pressure valve D stuck|P2757 Torque converter pressure valve stuck|P2759 Torque converter pressure valve circuit|"
        + "U0100 Lost contact with the engine computer|U0101 Lost contact with the transmission computer|U0121 Lost contact with the brake computer|U0129 Lost contact with the brake system computer";
    private static final Map<String, String> TEXT = new HashMap<>();
    static { for (String s : LIST.split("\\|")) TEXT.put(s.substring(0, 5), s.substring(6)); }

    /** Two bytes from the truck as the code a shop would write down. */
    public static String name(int hi, int lo) { return String.format("%c%d%X%02X", "PCBU".charAt(hi >> 6), hi >> 4 & 3, hi & 15, lo); }

    public static String describe(String code) {
        String t = TEXT.get(code);
        if (t != null) return t;
        if (code.startsWith("C")) return "Chassis: brakes, steering or stability";
        if (code.startsWith("B")) return "Body or airbag system";
        if (code.startsWith("U")) return "The truck's computers cannot talk to each other";
        switch (code.charAt(2)) { // the third character names the system, for standard and Toyota codes alike
            case '0': case '1': case '2': return "Fuel or air measurement";
            case '3': return "Ignition or misfire";
            case '4': return "Emissions equipment";
            case '5': return "Speed, idle or inputs";
            case '6': return "Engine computer";
            case '7': case '8': case '9': return "Transmission";
            default: return "Not in the dash's list. Look it up before clearing it";
        }
    }
}
