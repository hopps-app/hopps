import { defineHopplerWidget } from './element/HopplerWidgetElement';

export { HopplerWidgetElement, defineHopplerWidget, TAG_NAME } from './element/HopplerWidgetElement';
export type { HopplerChannel, HopplerLanguage, ReportMode, WidgetConfig } from './store/widgetStore';

// Importing the package registers <hoppler-widget>.
defineHopplerWidget();
