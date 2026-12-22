import { Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import useChartTheme from '../hooks/useChartTheme'

/** Donut chart of HTTP status groups: data = [{ group: '2xx', count }] */
export default function StatusPie({ data }) {
  const chart = useChartTheme()
  const visible = (data || []).filter((d) => d.count > 0)
  return (
    <ResponsiveContainer width="100%" height="100%">
      <PieChart>
        <Tooltip {...chart.tooltip} />
        <Legend wrapperStyle={chart.legendStyle} />
        <Pie
          data={visible}
          dataKey="count"
          nameKey="group"
          innerRadius="55%"
          outerRadius="80%"
          paddingAngle={2}
          stroke="none"
        >
          {visible.map((d) => (
            <Cell key={d.group} fill={chart.statusGroups[d.group] || chart.series[5]} />
          ))}
        </Pie>
      </PieChart>
    </ResponsiveContainer>
  )
}
