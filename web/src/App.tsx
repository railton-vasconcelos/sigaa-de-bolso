import { AgendaPage } from './features/agenda/AgendaPage';
import { useThemeMode } from './lib/theme';

export function App() {
  const { mode, toggleMode } = useThemeMode();
  return <AgendaPage mode={mode} onToggleMode={toggleMode} />;
}

export default App;
