export type User = {
  id: string;
  name: string;
  email: string;
  roles: string;
  verified?: boolean;
};
export type Kind = "trip" | "request";
export type Activity = {
  id: string;
  kind: Kind;
  ownerId?: string;
  requesterId?: string;
  tripId?: string;
  lat?: number;
  lon?: number;
  distance?: number;
  title: string;
  category: string;
  detail?: string;
  area?: string;
  mine: boolean;
  joined: boolean;
  status: string;
  createdAt: string;
  departureAt?: string;
  capacity: number;
  acceptedCount: number;
  budgetPaise: number;
  score?: number;
  explanation?: string;
};
export const areas: Record<string, number[]> = {
  Kolhapur: [16.7, 74.24],
  Mumbai: [19.08, 72.88],
  Bengaluru: [12.97, 77.59],
  Pune: [18.52, 73.86],
  Baner: [18.56, 73.79],
  Hinjewadi: [18.59, 73.74],
  Aundh: [18.56, 73.81],
  Kothrud: [18.51, 73.81],
  "Koregaon Park": [18.54, 73.89],
  "Viman Nagar": [18.57, 73.91],
  Wakad: [18.6, 73.76],
  Shivajinagar: [18.53, 73.85],
};
export const categories = [
  "Food",
  "Grocery",
  "Borrow",
  "Parcel",
  "Office",
  "Pharmacy",
  "Shopping",
  "Corporate",
];
