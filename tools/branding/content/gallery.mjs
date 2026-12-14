// Gallery copy and art direction. Feature claims were checked against the app's string
// resources (PIN + biometrics, early notifications, AMOLED pure black, Material You).
// `shot` names a key in originals/KEY_READY; `variant` picks the background family.

export const GALLERY = [
    { id: '01-home', shot: '01', shape: 'cookie9', icon: 'document', variant: 'light', rotate: 0, side: 'right' },
    { id: '02-writing', shot: '02', shape: 'squircle', icon: 'pen', variant: 'dark', rotate: 0, side: 'left' },
    // The checklist sits small at the top of the screen; a 1.08x crop of it is lifted
    // over the empty lower half (capture pixels x 20..800, y 414..826; wide enough for the Spanish items).
    { id: '03-checklists', shot: '03', shape: 'clover4', icon: 'checklist', variant: 'light', rotate: 0, side: 'right',
        zoom: { x: 20, y: 414, w: 780, h: 412, top: 1224, width: 840 } },
    { id: '04-organize', shot: '04', shape: 'arch', icon: 'folder', variant: 'dark', rotate: 0, side: 'left' },
    { id: '05-reminders', shot: '05', shape: 'sunny', icon: 'bell', variant: 'light', rotate: 0, side: 'right' },
    { id: '06-private', shot: '06', shape: 'pentagon', icon: 'lockShield', variant: 'amoled', rotate: 0, side: 'left' },
    { id: '07-personalize', shot: '07', shape: 'clover8', icon: 'paintBrush', variant: 'light', rotate: 0, side: 'right' },
    { id: '08-day-and-night', shot: '08', shape: 'cookie6', icon: 'moon', variant: 'split', rotate: 0, side: 'left' },
];

export const COPY = {
    en: {
        '01-home': ['Make room for your thoughts.', 'A simple home for your notes.'],
        '02-writing': ['Write your way.', 'Format naturally with Markdown.'],
        '03-checklists': ['Turn ideas into action.', 'Create checklists as you type.'],
        '04-organize': ['Everything in its place.', 'Organize notes with folders, pins and favorites.'],
        '05-reminders': ['Remember what matters.', 'Set reminders and get notified ahead of time.'],
        '06-private': ['Keep personal notes private.', 'Protect private notes with a PIN or biometrics.'],
        '07-personalize': ['Make Folio yours.', 'Choose your layout, text\u00A0size and Material You colors.'],
        // Split image: [left half, right half]; each half stays on its side of the seam.
        '08-day-and-night': [['Comfortable,', 'day or night.'], ['Light mode\nfor daytime.', 'Dark and pure black\nAMOLED at night.']],
    },
    es: {
        '01-home': ['Haz sitio para tus ideas.', 'Un lugar sencillo para tus notas.'],
        '02-writing': ['Escribe a tu manera.', 'Da formato con Markdown, de forma natural.'],
        '03-checklists': ['Convierte ideas en acciones.', 'Crea listas de tareas mientras escribes.'],
        '04-organize': ['Todo en su sitio.', 'Organiza tus notas con carpetas, fijadas y favoritas.'],
        '05-reminders': ['Recuerda lo importante.', 'Programa recordatorios y recibe un aviso anticipado.'],
        '06-private': ['Lo personal, en privado.', 'Protege tus notas privadas con un PIN o biometría.'],
        '07-personalize': ['Haz Folio a tu medida.', 'Elige la presentación, el tamaño\u00A0del\u00A0texto y los colores de Material You.'],
        '08-day-and-night': [['Cómodo de día', 'y de noche.'], ['Modo claro\npara el día.', 'Oscuro o negro puro\nAMOLED de noche.']],
    },
};

/** Repository and store taglines. */
export const TAGLINE = {
    en: 'A simple, private space for your notes.',
    es: 'Un espacio sencillo y privado para tus notas.',
};
