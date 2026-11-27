package com.goomer.menu.shared.application;

import com.goomer.menu.shared.domain.TimeWindow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Janela no formato primitivo de entrada e saída: {@code {weekday: 3, start: "18:00", end:
 * "20:00"}}.
 */
public record WindowData(int weekday, String start, String end) {

  public static WindowData of(TimeWindow window) {
    return new WindowData(window.weekday().value(), window.start().format(), window.end().format());
  }

  public TimeWindow toTimeWindow() {
    return TimeWindow.fromStrings(weekday, start, end);
  }

  public static List<TimeWindow> toTimeWindows(List<WindowData> windows) {
    return windows.stream().map(WindowData::toTimeWindow).toList();
  }

  public static List<WindowData> fromTimeWindows(List<TimeWindow> windows) {
    return windows.stream().map(WindowData::of).toList();
  }

  /** Para o log de auditoria, que guarda mapas simples. */
  public Map<String, Object> toMap() {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("weekday", weekday);
    map.put("start", start);
    map.put("end", end);
    return map;
  }

  public static List<Map<String, Object>> toMaps(List<WindowData> windows) {
    return windows.stream().map(WindowData::toMap).toList();
  }
}
