import LoginScreen from "./LoginScreen";
import MatchCentre from "./MatchCentre";
import { useAuth } from "./useAuth";

export default function App() {
  const auth = useAuth();
  return auth.token ? <MatchCentre auth={auth} /> : <LoginScreen auth={auth} />;
}