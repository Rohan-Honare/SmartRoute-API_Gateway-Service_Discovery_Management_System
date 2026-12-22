import { useMemo } from 'react'
import { useTheme } from '../context/ThemeContext'

const LIGHT = {
  grid: '#dbe2ec',
  axis: '#55657c',
  tooltipBg: '#ffffff',
  tooltipBorder: '#dbe2ec',
  tooltipText: '#0f1b2d',
  cursor: 'rgba(11, 31, 58, 0.06)',
  series: ['#1d4ed8', '#0f766e', '#b45309', '#7c3aed', '#be123c', '#475569'],
  primary: '#1d4ed8',
  secondary: '#0f766e',
  error: '#b91c1c',
  warning: '#b45309',
  statusGroups: { '2xx': '#15803d', '3xx': '#1d4ed8', '4xx': '#b45309', '5xx': '#b91c1c' },
}

const DARK = {
  grid: '#22385a',
  axis: '#98a9c1',
  tooltipBg: '#0e1c31',
  tooltipBorder: '#22385a',
  tooltipText: '#e8eef7',
  cursor: 'rgba(232, 238, 247, 0.08)',
  series: ['#60a5fa', '#2dd4bf', '#fbbf24', '#a78bfa', '#fb7185', '#94a3b8'],
  primary: '#60a5fa',
  secondary: '#2dd4bf',
  error: '#f87171',
  warning: '#fbbf24',
  statusGroups: { '2xx': '#4ade80', '3xx': '#60a5fa', '4xx': '#fbbf24', '5xx': '#f87171' },
}

export default function useChartTheme() {
  const { resolved } = useTheme()
  return useMemo(() => {
    const c = resolved === 'dark' ? DARK : LIGHT
    return {
      ...c,
      tooltip: {
        contentStyle: {
          background: c.tooltipBg,
          border: `1px solid ${c.tooltipBorder}`,
          borderRadius: 8,
          color: c.tooltipText,
          fontSize: 12,
          boxShadow: '0 4px 14px rgba(0,0,0,0.12)',
        },
        labelStyle: { color: c.tooltipText, fontWeight: 600 },
        itemStyle: { color: c.tooltipText },
        cursor: { fill: c.cursor, stroke: c.grid },
      },
      axisTick: { fill: c.axis, fontSize: 12 },
      legendStyle: { color: c.axis, fontSize: 12 },
    }
  }, [resolved])
}
